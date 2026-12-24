package app.aurora.tv.ui.player

import kotlinx.datetime.toKotlinLocalTime

import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.PaddingValues
import app.aurora.tv.ui.components.focusSoon
import android.view.KeyEvent as AKey
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.aurora.silo.lounge.TrackFocus
import app.aurora.silo.Catalog
import app.aurora.tv.ui.components.Toast
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.House
import app.aurora.silo.lounge.Intermission
import app.aurora.silo.lounge.SecondFeature
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SpeedBook
import app.aurora.silo.lounge.AutoSkip
import app.aurora.silo.lounge.LiveStats
import app.aurora.silo.lounge.NextUp
import app.aurora.silo.lounge.OnDeck
import app.aurora.silo.lounge.PictureFit
import app.aurora.silo.lounge.PreviousKey
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.silo.lounge.SubtitleLanguages
import app.aurora.silo.lounge.TrackNames
import app.aurora.silo.lounge.StillWatching
import app.aurora.silo.lounge.SubtitleRules
import app.aurora.silo.lounge.Stinger
import app.aurora.silo.PlayRequest
import app.aurora.silo.PlaybackSession
import app.aurora.silo.PlaybackUnavailable
import app.aurora.silo.StartRefusal
import app.aurora.silo.StartedPlayback
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.TimeRange
import app.aurora.silo.Trickplay
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ReportProblemPanel
import app.aurora.silo.QualityChange
import app.aurora.silo.StallWatch
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import app.aurora.silo.ReportOutcome
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.abs

private const val HIDE_AFTER_MS = 5_000L
/** The chapter strip over a playing film goes after this long without a key. */
private const val STRIP_HIDE_MS = 15_000L
/** Why the speed won't move, in the panel and as a short note. */
internal const val SPEED_LOCKED = "Speed stays at 1× for this sound. Your Fire TV is passing surround sound to your receiver untouched, and sound in that form can't be sped up. Choose a stereo audio track to change speed."
internal const val SPEED_LOCKED_SHORT = "Speed stays at 1×: surround sound is going to your receiver untouched. Choose a stereo audio track to change speed."
/** "Still watching?" needs this many episodes in a row as well as the profile's quiet time. */

private enum class Panel { None, Audio, Speed, Episodes, Chapters, FindSubs, SubTiming, Report }

private sealed interface Phase {
    data object Loading : Phase
    data object Playing : Phase
    data class Failed(val message: String) : Phase
    /** The film stands still and the player has no try left. The stream stays open behind the choice: if it moves, the choice goes. */
    data class Stalled(val message: String, val playerStuck: Boolean = false) : Phase
    data object StillWatching : Phase
    /** Paused so long that the stream went back to the server. Play opens it again at [at], in source seconds. */
    data class Parked(val at: Double) : Phase
    /** The film is over: rate it, and see what could follow. */
    data object FilmEnd : Phase
    /** The last episode on the server is over: say so, and show what else is on the go. */
    data object SeriesEnd : Phase
}

@Composable
fun PlayerScreen(initial: PlayRequest) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = graph.store.profile
    val settings = graph.settings

    remember { app.aurora.tv.Pulse.playAsked() }
    var req by remember { mutableStateOf(initial) }
    /** Bumped to reopen the same request, which an equal copy of req would not. */
    var reopen by remember { mutableIntStateOf(0) }
    /** Whether the stream on screen is a playlist, which reaches what it holds, or one long response, which reaches nothing on its own. */
    var hlsNow by remember { mutableStateOf(false) }
    /** How often this title was opened again because its stream starved. */
    var restarts by remember(req.contentId) { mutableIntStateOf(0) }
    /** Times a stalled stream was opened again since it last ran clean. */
    var reopens by remember(req.contentId) { mutableIntStateOf(0) }
    var jams by remember(req.contentId) { mutableIntStateOf(0) }
    /** Set once the server refused a lower quality for this title, so the stalled choice stops offering one. */
    var noLower by remember(req.contentId) { mutableStateOf(false) }
    /** Set when a session restarts while paused, so the new stream waits too. */
    // Saved with the page: an app taken down while the TV is off and built again on wake still comes back paused.
    var resumePaused by rememberSaveable { mutableStateOf(false) }
    var phase by remember { mutableStateOf<Phase>(Phase.Loading) }
    var engine by remember { mutableStateOf<Engine?>(null) }
    var session by remember { mutableStateOf<PlaybackSession?>(null) }
    var started by remember { mutableStateOf<StartedPlayback?>(null) }
    var watch by remember { mutableStateOf<Item?>(null) }
    var next by remember { mutableStateOf<Item?>(null) }
    var shuffle by remember { mutableStateOf<app.aurora.silo.Shuffle?>(null) }
    var trick by remember { mutableStateOf<Trickplay?>(null) }
    var subtitle by remember { mutableStateOf<SubtitleTrack?>(null) }

    var controls by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(Panel.None) }
    // The part of the Playback panel last looked at: the panel comes back on it.
    var playbackPart by remember { mutableStateOf(PlaybackPart.Speed) }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubSec by remember { mutableStateOf<Double?>(null) }
    var postPlayDismissed by remember { mutableStateOf(false) }
    /** The range Silo's setting skipped a moment ago, while its Undo pill shows. */
    var skipUndo by remember { mutableStateOf<MarkerSegment?>(null) }
    var fit by remember { mutableStateOf(PictureFit.of(settings.pictureFit)) }
    var liveStats by remember { mutableStateOf(settings.liveStats) }
    var autoplays by remember { mutableIntStateOf(0) }
    val skipped = remember { mutableStateMapOf<String, Boolean>() }
    var subStyle by remember { mutableStateOf<app.aurora.silo.SubtitleStyle?>(null) }
    var subsOnline by remember { mutableStateOf(false) }
    var syncOn by remember { mutableStateOf(false) }
    var wantSubLanguage by remember { mutableStateOf<String?>(null) }
    var modeNote by remember { mutableStateOf<String?>(null) }
    /** The audio track picked here when the stream switched without a new session. */
    var audioPick by remember { mutableStateOf<Int?>(null) }
    /** The app's own sound decoder failed in this visit to the player: every stream after that is asked for without it. */
    var ownSoundBroken by remember { mutableStateOf(false) }
    fun deviceNow(): app.aurora.silo.DeviceProfile = graph.device.let { if (ownSoundBroken) it.withoutOwnSound() else it }
    // Tracks the viewer picked by hand. They carry to the next episode when it has a match,
    // so French audio or English SDH subtitles don't reset every 40 minutes.
    var carryAudio by remember { mutableStateOf<app.aurora.silo.AudioTrack?>(null) }
    var carrySub by remember { mutableStateOf<SubtitleTrack?>(null) }
    var carrySubSet by remember { mutableStateOf(false) }
    var pausedInfo by remember { mutableStateOf(false) }
    var dvNote by remember { mutableStateOf<String?>(null) }

    // Cinema touches.
    /** When the sleep timer stops playback, on the wall clock. Null is off. */
    var sleepAt by remember { mutableStateOf<Long?>(null) }
    /** The sleep timer's setting: minutes, -1 for the end of this film or episode, null for off. */
    var sleepChoice by remember { mutableStateOf<Int?>(null) }
    var sleepLeft by remember { mutableStateOf<Long?>(null) }
    /** Milliseconds left of an intermission. Null while the film runs. */
    var breakLeft by remember { mutableStateOf<Long?>(null) }
    var breakAsk by remember { mutableStateOf(false) }
    /** The film whose break was already offered: once a film. */
    var breakOffered by remember { mutableStateOf<String?>(null) }
    var stingerShown by remember { mutableStateOf(false) }
    /** The source second where subtitles shown for a jump back go off again. */
    var peekUntil by remember { mutableStateOf<Double?>(null) }
    var swapSaid by remember { mutableStateOf<String?>(null) }
    /** A peek asked for while the jump goes through the server: shown once the new stream is open. */
    var peekWaiting by remember { mutableStateOf<Pair<SubtitleTrack, Double>?>(null) }
    val breakFocus = remember { FocusRequester() }
    /** OK is down on a clean screen. Let go quickly it pauses; held, the film runs at double speed. */
    var okDown by remember { mutableStateOf(false) }
    var okHeld by remember { mutableStateOf(false) }
    /** The speed to go back to when a held OK is let go. Null while nothing is held. */
    var heldFrom by remember { mutableStateOf<Float?>(null) }
    var lockTold by remember { mutableStateOf(false) }
    val incognito = req.incognito

    // A Lounge channel: the film on air, joined where the schedule has reached.
    val channelId = req.channelId
    var channels by remember { mutableStateOf(graph.lounge.channelsNow().orEmpty()) }
    LaunchedEffect(channelId) { if (channelId != null && channels.isEmpty()) channels = runCatching { graph.lounge.channels() }.getOrDefault(emptyList()) }
    val channel = channels.firstOrNull { it.id == channelId }
    /** True for a few seconds after a channel's film starts: what is on, and what follows. */
    var channelNote by remember { mutableStateOf(false) }
    fun tuneTo(ch: Channel?) {
        val r = ch?.let { graph.lounge.tuneIn(it) }
        when { r == null -> nav.back(); r == req -> reopen++; else -> req = r }
    }
    fun surf(up: Boolean) { channelId?.let { id -> Channels.neighbour(channels, id, up) }?.let { tuneTo(it) } }

    val playFocus = remember { FocusRequester() }
    val scrubFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val forwardFocus = remember { FocusRequester() }
    /** Where a jump through the server is heading while the stream opens again. More presses move it. */
    var seekingTo by remember(req.contentId) { mutableStateOf<Double?>(null) }
    /** The size of the jump button last pressed: OK pressed again while the stream opens repeats it. */
    var lastJump by remember { mutableStateOf<Double?>(null) }
    /** The control a jump through the server was pressed on. Focus returns to it when the film is back. */
    var refocus by remember { mutableStateOf<FocusRequester?>(null) }
    val skipFocus = remember { FocusRequester() }
    /** The chapter strip was opened from the bare picture, and closes to that. */
    var stripOverPicture by remember { mutableStateOf(false) }
    val skipUndoFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }

    // ---------------------------------------------------------------- time, in source seconds
    fun offset(): Double = started?.plan?.timeline?.offsetSeconds ?: 0.0
    fun srcPos(): Double = (engine?.positionMs ?: 0L) / 1000.0 + offset()
    fun srcDuration(): Double = started?.plan?.source?.durationSeconds ?: started?.playing?.durationSeconds
        ?: watch?.totalSeconds?.takeIf { it > 0 } ?: ((engine?.durationMs ?: 0L) / 1000.0 + offset())

    fun report(paused: Boolean) {
        val e = engine ?: return
        if (graph.demo) { if (!req.leavesNoTrace) watch?.let { graph.demoCatalog.recordPosition(it.id, srcPos()) }; return }
        val s = session ?: return
        val p = e.positionMs / 1000.0
        val at = srcPos()
        scope.launch {
            // Silo dropped the session (30 quiet minutes, or a server restart): open a new one where the viewer is.
            val out = s.report(p, paused)
            if (out == ReportOutcome.Expired && session === s) {
                // Waiting for data is not paused: a stream reopened while it buffers plays on.
                val wasPlaying = engine?.let { it.playing || it.waiting } == true
                req = req.copy(startAt = at)
                if (!wasPlaying) resumePaused = true
            }
            // An admin, or Silo's paused timeout, ended it on purpose. Restarting would undo that.
            if (out == ReportOutcome.Ended && session === s) {
                Toast.show("Silo ended this stream. It stayed paused too long, or the server owner stopped it.")
                nav.back()
            }
        }
    }

    fun finishSession() {
        val e = engine
        val s = session
        if (e == null) {
            // Between plans during failure recovery there is no engine, but the session is still open.
            if (s != null && s.isStarted) { graph.playbackLeaving(); graph.streams.close { try { s.stop(s.started.playerStartSeconds, true) } finally { graph.playbackEnded() } } }
            session = null
            return
        }
        val pos = srcPos()
        if (graph.demo && !req.leavesNoTrace) watch?.let { graph.demoCatalog.recordPosition(it.id, pos) }
        val playerSec = e.positionMs / 1000.0
        val paused = !e.playing && !e.waiting
        // Home is read again once Silo holds the last position, so the row and the hero show this title where it was left.
        if (s != null) { graph.playbackLeaving(); graph.streams.close { try { s.stop(playerSec, paused) } finally { graph.playbackEnded() } } }
        else if (graph.demo) graph.playbackEnded()
        e.release()
        engine = null; session = null
    }

    // ---------------------------------------------------------------- failure recovery
    var recovering by remember { mutableStateOf(false) }

    /**
     * The file failed on this Fire TV: a decoder, container or audio output error. Ask Silo for
     * another route to the same spot, such as a remux or a transcode, before showing an error.
     * A dropped connection has no kind and gets the plain Try Again instead.
     */
    // ---------------------------------------------------------------- buffering quality
    val stalls = remember { StallWatch { android.os.SystemClock.elapsedRealtime() } }
    /** Milliseconds left on "Quality lowered to stop buffering · Restore quality". */
    var undoLeft by remember { mutableStateOf<Long?>(null) }
    /** Milliseconds left on "Playback keeps buffering · Lower quality · Keep quality". */
    var askLeft by remember { mutableStateOf<Long?>(null) }
    /** The viewer kept or restored the quality: no more lowering or asking for this title. */
    var answered by remember { mutableStateOf<String?>(null) }
    var cantLowerShown by remember { mutableStateOf<String?>(null) }
    var fixedSaid by remember { mutableStateOf<String?>(null) }
    var changing by remember { mutableStateOf(false) }
    val undoFocus = remember { FocusRequester() }

    /**
     * The sound track for a new stream of the file itself: the one picked in the panel, else the plan's, else a
     * Dolby twin of the plan's lossless track. The panel then ticks the track which plays.
     */
    fun soundFor(st: StartedPlayback): Int? {
        val named = soundAtStart(st) ?: return null
        audioPick?.takeIf { it in st.playing.audioTracks.indices }?.let { return it }
        val at = soundAtStart(st, session?.device ?: deviceNow(), byHand = req.audioTrackIndex != null) ?: return named
        if (at != named) { audioPick = at; Trace.say(app.aurora.silo.lounge.OwnSound.twinLine(st.playing.audioTracks, named, at)) }
        return at
    }

    /** Swaps in a plan Silo just made: a recovery, a lowering or a quality pick. */
    fun adopt(st: StartedPlayback, paused: Boolean) {
        val speed = engine?.speed ?: 1f
        engine?.release(); engine = null
        started = st
        val inv = st.plan.subtitle?.inventory.orEmpty()
        val sidecars = inv.filter { it.delivery == "sidecar" && it.url != null }.map { it to graph.playback.streamUrl(it.url!!) }
        val embedded = inv.filter { it.delivery == "embedded" }
        subtitle = subtitle?.let { old -> inv.firstOrNull { it.trackId == old.trackId } }
        val hls = st.plan.stream.protocol.contains("hls") || st.url.contains(".m3u8"); hlsNow = hls
        dvNote = FireTvCodecs.avoidDolbyVision(st.plan.source, graph.device.capabilities.hdrDetails?.dolbyVisionProfiles?.isNotEmpty() == true)
        Trace.say("start: new plan, delivery=${st.plan.delivery} file=${st.playing.fileId} (${app.aurora.tv.ui.screens.versionLabel(st.playing)}) hls=$hls needs=${st.plan.deliveredKbps} kbps at=${st.playerStartSeconds.toInt()} s offset=${st.plan.timeline.offsetSeconds.toInt()} s")
        engine = ExoEngine(context, graph.http, st.url, hls, sidecars, (st.playerStartSeconds * 1000).toLong(), subtitle,
            embedded = embedded, avoidDolbyVision = dvNote != null, needKbps = st.plan.deliveredKbps, seekable = hls || st.plan.timeline.canSeekAnywhere, offsetMs = (st.plan.timeline.offsetSeconds * 1000).toLong(), initialAudio = soundFor(st), audioCount = soundTracks(st), ownSound = settings.ownSound).also { if (paused) it.pause(); if (speed != 1f) it.changeSpeed(speed) }
        subStyle?.let { engine?.applySubtitleStyle(it) }
        stalls.newPlan(hls)
        phase = Phase.Playing
    }

    /**
     * The file failed on this Fire TV: a decoder, container or audio output error. Ask Silo for
     * another route to the same spot, such as a remux or a transcode, before showing an error.
     * A dropped connection has no kind and gets the plain Try Again instead.
     */
    fun tryRecover(e: Engine): Boolean {
        val s = session ?: return false
        val kind = e.errorKind ?: return false
        if (graph.demo || recovering || !s.canRecover) return false
        recovering = true
        val playerSec = e.positionMs / 1000.0
        val msg = e.error
        val ownFailed = e.ownSoundFailed
        if (ownFailed) { ownSoundBroken = true; Trace.say("sound: the app's own decoder failed, the next plan goes without it") }
        phase = Phase.Loading
        e.release(); engine = null
        scope.launch {
            val st = try { s.recover(playerSec, kind, msg, ownSoundFailed = ownFailed) } catch (c: CancellationException) { throw c } catch (x: Exception) { null }
            if (st == null || session !== s) {
                recovering = false
                if (session === s) phase = Phase.Failed(msg ?: "Playback stopped.")
                return@launch
            }
            adopt(st, paused = false)
            recovering = false
            Toast.show(recoveredText(st.plan.deliveryLabel))
        }
        return true
    }

    /**
     * Asks Silo for the same title at another quality, from where it is. The current stream keeps
     * playing until the new plan arrives, so a refusal costs nothing.
     */
    fun changeQuality(op: suspend (PlaybackSession, Double) -> QualityChange, after: (QualityChange) -> Unit) {
        val s = session ?: return
        val e = engine ?: return
        if (changing || recovering) return
        changing = true
        val playerSec = e.positionMs / 1000.0
        val paused = !e.playing && !e.waiting
        scope.launch {
            val r = try { op(s, playerSec) } catch (c: CancellationException) { throw c } catch (x: Exception) { QualityChange.Failed }
            if (session !== s) { changing = false; return@launch }
            when (r) {
                is QualityChange.Lowered -> adopt(r.started, paused)
                is QualityChange.NotLower -> adopt(r.started, paused)
                is QualityChange.Changed -> adopt(r.started, paused)
                else -> Unit
            }
            changing = false
            after(r)
        }
    }

    fun cantLower() {
        val id = watch?.id
        if (cantLowerShown != id) { cantLowerShown = id; Toast.show("Can't lower quality for this video") }
        stalls.suppress(StallWatch.NO_LOWER_COOLDOWN_MS)
    }

    /** Lowers Auto at once. [undo] shows Restore quality; from the ask-first prompt a note is enough. */
    fun lowerQuality(undo: Boolean) {
        val observed = engine?.throughputKbps
        changeQuality({ s, p -> s.lower(p, observed) }) { r ->
            when (r) {
                is QualityChange.Lowered -> if (undo) undoLeft = 15_000 else Toast.show("Quality lowered to stop buffering")
                is QualityChange.NotLower, QualityChange.NoLowerRung -> cantLower()
                else -> stalls.suppress(StallWatch.REARM_AFTER_UNADOPTED_MS)
            }
        }
    }

    fun restoreQuality() {
        undoLeft = null
        answered = watch?.id
        changeQuality({ s, p -> s.restore(p) }) { r -> if (r == QualityChange.Failed) Toast.show("Couldn't reach Silo. Try again.") }
    }

    /** Playback kept buffering. Silo's setting says what to do: lower at once (the default), ask, or nothing. */
    fun onBuffering() {
        val s = session ?: return
        val mode = graph.features.bufferingMode
        when {
            mode == "never" || answered == watch?.id -> stalls.suppress(StallWatch.STALL_WINDOW_MS)
            s.quality != "auto" -> {
                // A fixed quality is the viewer's word and stays. Said once per title: why it stops, and the way out.
                val id = watch?.id
                if (fixedSaid != id) {
                    fixedSaid = id
                    val line = app.aurora.silo.lounge.StallWords.fixedQuality(started?.plan?.deliveredKbps, engine?.throughputKbps)
                    Trace.say("buffering: $line"); Toast.show(line)
                }
                stalls.suppress(StallWatch.STALL_WINDOW_MS)
            }
            undoLeft != null || askLeft != null || changing -> Unit
            mode == "ask" -> askLeft = 15_000
            else -> lowerQuality(undo = true)
        }
    }

    // An activity with no display of its own (a window being torn down) has no mode to name.
    fun currentMode(a: android.app.Activity?): String? = a?.let { act ->
        @Suppress("DEPRECATION") val d = runCatching { if (android.os.Build.VERSION.SDK_INT >= 30) act.display else act.windowManager.defaultDisplay }.getOrNull()
        d?.mode?.let { m -> "${m.physicalWidth}x${m.physicalHeight} @ ${"%.3f".format(m.refreshRate)} Hz" }
    }

    /** Opens the stream again at [at] through the server. A request equal to the last one still opens. */
    fun openAgain(at: Double) { val r = req.copy(startAt = at); if (r == req) reopen++ else req = r }

    /** The rate of this device's own link, Wi-Fi or cable, as the system reports it. Null when it says nothing. */
    fun linkKbps(): Int? = runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        LiveStats.measuredLink(cm?.getNetworkCapabilities(cm.activeNetwork)?.linkDownstreamBandwidthKbps)
    }.getOrNull()

    /** Jumps to [target]. True when the jump went through the server, which opens a new stream there. */
    fun seekSource(target: Double, jump: Double? = null): Boolean {
        // No jump while a stream is still opening: there is no position yet to jump from.
        if (engine == null || phase != Phase.Playing) return false
        val t = target.coerceIn(0.0, (srcDuration() - Stuck.END_GUARD_S).coerceAtLeast(0.0))
        val s = session
        // A playlist reaches what it holds. One long response with no index reaches nothing: the player could only start it over.
        val held = if (hlsNow) offset()..(srcPos() + (engine?.bufferedAheadMs ?: 0L) / 1000.0) else null
        if (s != null && s.needsRestartFor(t, held)) {
            // The stream does not hold this point: open a new session there.
            Trace.say("seek to ${t.toInt()} s goes through the server")
            seekingTo = t; lastJump = jump
            req = req.copy(startAt = t)
            return true
        }
        // Said in the log, so a stall can be read as before the jump or after it.
        Trace.say("seek to ${t.toInt()} s inside the stream, from ${srcPos().toInt()} s")
        engine?.seekTo(((t - offset()) * 1000).toLong())
        engine?.let { report(!it.playing && !it.waiting) }
        return false
    }
    // Presses while the stream opens again add up, and the stream opens once more where they end.
    LaunchedEffect(seekingTo) {
        val t = seekingTo ?: return@LaunchedEffect
        if (t == req.startAt) return@LaunchedEffect
        delay(SeekQueue.SETTLE_MS)
        Trace.say("presses during the opening moved the jump to ${t.toInt()} s")
        req = req.copy(startAt = t)
    }

    /**
     * With subtitles off, a jump back of up to 90 seconds shows them until the film is back at
     * [from]: the line just missed, read once, with no trip to the subtitle menu.
     */
    fun peekSubtitles(from: Double, to: Double) {
        if (!settings.subsOnSkipBack || to >= from || from - to > 90) return
        val cur = subtitle
        // Full subtitles are on already: nothing to add.
        if (cur != null && !cur.forced) return
        val en = engine ?: return
        val mine = profile?.subtitleLanguage?.takeIf { it.isNotBlank() } ?: "en"
        // Forced subtitles carry the translated lines only. For the stretch missed, every line shows.
        val track = SubtitleRules.peek(cur, mine, started?.plan?.subtitle?.inventory.orEmpty())
            ?: (if (graph.demo && cur == null) SubtitleTrack("demo-en", 99, "srt", "en", null) else null) ?: return
        // The jump opens a new stream: this player is about to close, and the peek belongs to the next one.
        if (seekingTo != null) {
            peekWaiting = track to maxOf(peekWaiting?.second ?: 0.0, from + 1)
            Trace.say("subtitle ${track.trackId}: kept for the jump back, shown when the new stream opens")
            return
        }
        // A track the stream lacks would need a new session, a restart worse than a missed line: no peek then.
        if (en.showSubtitle(track, peek = true)) { Trace.say("subtitle ${track.trackId}: shown for the jump back, until ${(from + 1).toInt()} s"); peekUntil = maxOf(peekUntil ?: 0.0, from + 1) }
    }

    fun touch() { lastInput = System.currentTimeMillis(); autoplays = 0; pausedInfo = false }

    /** A long pause: the stream goes back to the server, the page and the place stay. See [app.aurora.silo.lounge.Park]. */
    fun park() {
        val at = srcPos()
        Trace.say("paused ${app.aurora.silo.lounge.Park.AFTER_MS / 60_000} min with no key: stream handed back at ${at.toInt()} s")
        controls = false; scrubSec = null; undoLeft = null; askLeft = null
        finishSession()
        phase = Phase.Parked(at)
    }
    fun carryOn(at: Double) {
        Trace.say("carry on after a long pause at ${at.toInt()} s")
        resumePaused = false; touch()
        phase = Phase.Loading
        openAgain(at)
    }
    val activity = context as? android.app.Activity

    // ---------------------------------------------------------------- start or restart
    LaunchedEffect(req, reopen) {
        finishSession()
        phase = Phase.Loading
        postPlayDismissed = false
        skipUndo = null
        skipped.clear()
        try {
            if (graph.demo) {
                val w = graph.catalog.watch(req.contentId)
                watch = w; started = null
                val startSec = req.startAt ?: if (w.played || w.resumeSeconds <= 0) 0.0 else (w.resumeSeconds - settings.resumeRewind).coerceAtLeast(0.0)
                engine = DemoEngine(w.stillUrl ?: w.backdropUrl ?: w.seriesBackdropUrl, (w.totalSeconds * 1000).toLong(), (startSec * 1000).toLong(), scope)
                // The demo has no tracks to read: a title made in another language stands in for foreign sound.
                val lang = SubtitleRules.code(w.originalLanguage)
                if (subtitle == null && !carrySubSet && settings.subsForForeignAudio && lang != null && lang != "en" && !settings.subsKeptOff(w.seriesId ?: w.id)) {
                    subtitle = SubtitleTrack("demo-en", 1, "srt", "en", "English")
                    Toast.show("Subtitles on: this is in ${app.aurora.tv.ui.screens.languageName(lang)}")
                }
                subtitle?.let { engine?.showSubtitle(it) }
            } else {
                val p = profile ?: throw IllegalStateException("Pick a profile first.")
                val feat = graph.features
                // Silo's Preferred quality and Maximum bitrate, as the profile set them in Settings or on the web.
                val asProfile = p.copy(qualityPreference = feat.preferredQuality.takeIf { it != "auto" } ?: p.qualityPreference)
                var s = PlaybackSession(graph.catalog, graph.playback, deviceNow(), asProfile, settings.versionDefault) { cappedKbps(graph.recentKbps(), feat.maxBitrateKbps) }
                // Resume a few seconds early, as the profile asks.
                val wantAudio = carryAudio?.takeIf { req.audioTrackIndex == null }
                val preAt = System.currentTimeMillis()
                val pre = if ((req.startAt == null && settings.resumeRewind > 0) || wantAudio != null) runCatching { graph.catalog.watch(req.contentId) }.getOrNull() else null
                if (pre != null) Trace.say("opening: title details in ${System.currentTimeMillis() - preAt} ms")
                val resumeAt = pre?.takeIf { req.startAt == null && settings.resumeRewind > 0 && it.resumeSeconds > settings.resumeRewind }?.let { it.resumeSeconds - settings.resumeRewind }
                val carriedAudio = wantAudio?.let { a -> pre?.versions?.firstOrNull()?.audioTracks?.let { list -> matchAudio(list, a) } }
                val ask = if (carriedAudio != null) req.copy(audioTrackIndex = carriedAudio) else req
                val first = if (resumeAt != null) ask.copy(startAt = resumeAt) else ask
                // One stream from this app at a time: this opening waits for the one before it and for the stream being closed.
                // Let the start finish even if the viewer backs out, so the session it opens is stopped, not left open.
                val asked = System.currentTimeMillis()
                suspend fun open(with: PlaybackSession) = graph.streams.open {
                    with.say = Trace::say
                    // Time spent before this line went to the title's details and to the stream before this one closing.
                    Trace.say("opening: ${System.currentTimeMillis() - asked} ms waiting for the stream before")
                    try {
                        withContext(NonCancellable) { with.start(first, pre) }
                    } finally {
                        if (!currentCoroutineContext().isActive && with.isStarted) graph.streams.close { with.stop(with.started.playerStartSeconds, true) }
                    }
                }
                val st = try { open(s) } catch (e: PlaybackUnavailable) {
                    // Silo says the same ask could pass in a moment: a stream just closed still in its count, or a busy
                    // moment at the start. One quiet second try, then the viewer is told.
                    if (!e.retryable) throw e
                    Trace.say("start refused (${e.reason}), one more try in ${StartRefusal.WAIT_MS} ms")
                    delay(StartRefusal.WAIT_MS)
                    s = PlaybackSession(graph.catalog, graph.playback, deviceNow(), asProfile, settings.versionDefault) { cappedKbps(graph.recentKbps(), feat.maxBitrateKbps) }
                    open(s)
                }
                ensureActive()
                // More presses came while this stream opened and the jump has moved on: this stream is not the
                // one wanted. It is closed here and the next opening, at the place the presses reached, waits for that.
                val heading = seekingTo
                if (heading != null && req.startAt != null && heading != req.startAt) {
                    Trace.say("the jump moved on to ${heading.toInt()} s while ${req.startAt?.toInt()} s opened: closing this one")
                    graph.streams.close { s.stop(st.playerStartSeconds, true) }
                    return@LaunchedEffect
                }
                session = s; started = st; watch = st.watch; audioPick = null
                val inv = st.plan.subtitle?.inventory.orEmpty()
                val sidecars = inv.filter { it.delivery == "sidecar" && it.url != null }.map { it to graph.playback.streamUrl(it.url!!) }
                val embedded = inv.filter { it.delivery == "embedded" }
                val chosen = st.plan.subtitle?.takeIf { it.mode != "off" && it.mode != "burn_in" }?.trackId?.let { id -> inv.firstOrNull { it.trackId == id } }
                // A subtitle just fetched from a provider: pick the newest track in its language.
                val fetched = wantSubLanguage?.let { lang -> inv.lastOrNull { it.language?.startsWith(lang.take(2), ignoreCase = true) == true } }
                wantSubLanguage = null
                val carried = if (carrySubSet && req.subtitleTrackIndex == null) carrySub?.let { c -> matchSubtitle(inv, c) } else null
                subtitle = when {
                    req.subtitleTrackIndex == -1 -> null
                    fetched != null -> fetched
                    carrySubSet && req.subtitleTrackIndex == null && carrySub == null -> null // Off stays off
                    carried != null -> carried
                    else -> chosen ?: subtitle?.let { old -> inv.firstOrNull { it.trackId == old.trackId } }
                }
                // Sound in another language and no subtitles chosen: show them in the profile's language.
                // Off picked by hand, for this title or earlier in the series, stays off.
                if (subtitle == null && settings.subsForForeignAudio && req.subtitleTrackIndex != -1 && !carrySubSet && !settings.subsKeptOff(st.watch.seriesId ?: st.watch.id)) {
                    val tracks = st.playing.audioTracks
                    val playing = tracks.getOrNull(ask.audioTrackIndex ?: st.plan.selectedTracks?.audio?.index ?: st.playing.effectiveAudioTrackIndex ?: -1) ?: tracks.firstOrNull { it.default } ?: tracks.firstOrNull()
                    val mine = p.subtitleLanguage.takeIf { it.isNotBlank() } ?: "en"
                    SubtitleRules.forForeignAudio(playing?.language, mine, inv)?.let { t ->
                        subtitle = t
                        Toast.show("Subtitles on: the sound is in ${app.aurora.tv.ui.screens.languageName(SubtitleRules.code(playing?.language) ?: "")}")
                    }
                }
                val hls = st.plan.stream.protocol.contains("hls") || st.url.contains(".m3u8"); hlsNow = hls
                // Switch the TV's mode first, from what Silo knows of the file, so it resyncs before the picture starts.
                val fps = st.plan.source?.frameRate?.toFloat()
                if (fps != null && settings.matchFrameRate != "off" && activity != null) {
                    modeNote = DisplayMatch.apply(activity, fps, st.plan.source?.height, settings.matchFrameRate == "rate_res")
                    if (modeNote != null) delay(1500)
                }
                dvNote = FireTvCodecs.avoidDolbyVision(st.plan.source, graph.device.capabilities.hdrDetails?.dolbyVisionProfiles?.isNotEmpty() == true)
                engine = ExoEngine(context, graph.http, st.url, hls, sidecars, (st.playerStartSeconds * 1000).toLong(), subtitle,
                    embedded = embedded, avoidDolbyVision = dvNote != null, needKbps = st.plan.deliveredKbps, seekable = hls || st.plan.timeline.canSeekAnywhere, offsetMs = (st.plan.timeline.offsetSeconds * 1000).toLong(), initialAudio = soundFor(st), audioCount = soundTracks(st), ownSound = settings.ownSound)
                stalls.newAttempt(hls); undoLeft = null; askLeft = null
                peekWaiting?.let { (want, until) ->
                    peekWaiting = null
                    val t = inv.firstOrNull { it.trackId == want.trackId } ?: matchSubtitle(inv, want)
                    if (subtitle == null && t != null && st.playerStartSeconds + st.plan.timeline.offsetSeconds < until && engine?.showSubtitle(t, peek = true) == true) {
                        Trace.say("subtitle ${t.trackId}: shown for the jump back, until ${until.toInt()} s")
                        peekUntil = until
                    } else Trace.say("subtitle ${want.trackId}: not shown for the jump back" + when {
                        t == null -> ", the new stream does not list it"
                        subtitle != null -> ", subtitles are on"
                        st.playerStartSeconds + st.plan.timeline.offsetSeconds >= until -> ", the new stream starts at ${(st.playerStartSeconds + st.plan.timeline.offsetSeconds).toInt()} s, after it"
                        // A server-made stream on the Cube said nothing more: name how the track comes, so the next check shows why.
                        else -> ", the player would not take it (delivery=${t.delivery}, codec=${t.codec})"
                    })
                }
                Trace.say("start: delivery=${st.plan.delivery} file=${st.playing.fileId} (${app.aurora.tv.ui.screens.versionLabel(st.playing)}) ${if (st.swapped) "in place of ${st.version.fileId} (${app.aurora.tv.ui.screens.versionLabel(st.version)}) " else ""}hls=$hls needs=${st.plan.deliveredKbps} kbps at=${st.playerStartSeconds.toInt()} s offset=${st.plan.timeline.offsetSeconds.toInt()} s asked=${req.startAt?.toInt()} seekAnywhere=${st.plan.timeline.canSeekAnywhere} paused=$resumePaused")
                if (st.swapped) {
                    val said = app.aurora.silo.lounge.PickedFile.note(app.aurora.tv.ui.screens.versionLabel(st.version, length = false), app.aurora.tv.ui.screens.versionLabel(st.playing, length = false), st.pickRefused)
                    Trace.say("version: $said")
                    // Said once per title: a jump opens the stream again and the answer is the same.
                    if (swapSaid != st.watch.id) { swapSaid = st.watch.id; Toast.show(if (st.pickRefused != null) "Your server would not play the picked file here. More, then Stream, says why." else "Your server chose another file than the one ticked. More, then Stream, says which.") }
                }
                if (ask.fileId == null && settings.versionDefault != app.aurora.silo.lounge.VersionPick.BEST) Trace.say("version: this Fire TV's default is \"${app.aurora.silo.lounge.VersionPick.label(settings.versionDefault)}\"")
                st.plan.selectedTracks?.audio?.index?.let { i -> st.playing.audioTracks.getOrNull(i)?.let { a -> Trace.say("sound: the plan names track ${i + 1} of ${st.playing.audioTracks.size} (${a.codec} ${a.channels} ch)") } }
                if (resumePaused) { engine?.pause(); resumePaused = false }
            }
            subStyle?.let { engine?.applySubtitleStyle(it) }
            phase = Phase.Playing
            if (seekingTo == req.startAt) seekingTo = null
            controls = true; touch()
            channelNote = req.channelId != null
            val w = watch!!
            okDown = false; okHeld = false; heldFrom = null
            // A speed chosen for this series holds for every episode of it. A bitstream snaps back to 1 by itself.
            SpeedBook.get(settings.seriesSpeeds, w.seriesId)?.let { engine?.changeSpeed(it) }
            if (incognito) Toast.show("Incognito: nothing about this goes into your history")
            val sid = req.shuffleId
            // A channel's next film comes from its schedule when this one ends.
            next = if (req.channelId != null) null else if (sid == null) nextEpisodeOf(graph.catalog, w) else runCatching {
                // A shuffle plays Silo's pick next, never the following episode.
                (shuffle?.takeIf { it.id == sid && it.current.id == w.id } ?: graph.catalog.shuffle(sid)).also { shuffle = it }.next.takeIf { it.id != w.id }
            }.getOrNull()
            trick = started?.playing?.takeIf { it.trickplayAvailable }?.let { v -> runCatching { graph.catalog.trickplay(w.id, v.fileId) }.getOrNull() }
        } catch (c: CancellationException) { throw c } catch (e: Exception) {
            // The account's limit of videos at once: say what is playing, so the household knows which one to stop.
            Trace.say("error: the start failed before a stream opened: ${e.javaClass.simpleName}" + ((e as? app.aurora.silo.SiloException)?.let { " http ${it.status}" } ?: ""))
            phase = Phase.Failed(if (e is PlaybackUnavailable && e.reason == StartRefusal.LIMIT) StartRefusal.atLimit(e.message, graph.catalog.activeStreams()) else friendly(e))
        }
    }

    LaunchedEffect(Unit) {
        subStyle = runCatching { graph.catalog.subtitleStyle() }.getOrNull()?.also { engine?.applySubtitleStyle(it) }
        subsOnline = runCatching { graph.catalog.subtitleProvidersOn() }.getOrDefault(false)
        syncOn = runCatching { graph.catalog.subtitleSyncOn() }.getOrDefault(false)
    }
    // Fallback: match the TV's frame rate once the stream reports it, when Silo did not know it.
    LaunchedEffect(engine?.videoFrameRate, settings.matchFrameRate) {
        val fps = engine?.videoFrameRate ?: return@LaunchedEffect
        if (settings.matchFrameRate == "off" || activity == null) return@LaunchedEffect
        modeNote = DisplayMatch.apply(activity, fps, engine?.videoHeight, settings.matchFrameRate == "rate_res")
        if (modeNote != null) { delay(4000); modeNote = null }
    }
    LaunchedEffect(modeNote) { if (modeNote != null) { delay(4000); modeNote = null } }
    DisposableEffect(Unit) { onDispose { activity?.let { DisplayMatch.restore(it) } } }

    // ---------------------------------------------------------------- clocks
    LaunchedEffect(engine) {
        val e = engine ?: return@LaunchedEffect
        var lastReport = System.currentTimeMillis()
        var lastTick = lastReport
        var seeks = e.seeks
        var calmFrom = 0L
        var pausedFrom = 0L
        while (isActive) {
            // Four updates a second while the timeline shows; one when the screen is clean, to spare the stick.
            delay(if (controls || scrubSec != null || undoLeft != null || askLeft != null) 250 else 1000)
            e.tick()
            val now = System.currentTimeMillis()
            // Buffering watch: seeks own the wait after them; a trigger lowers or asks.
            if (e.seeks != seeks) { seeks = e.seeks; stalls.exempt() }
            if (!graph.demo && phase == Phase.Playing && stalls.update(e.playing, e.waiting, e.bufferedAheadMs, e.msSinceLastByte)) onBuffering()
            // The buffer is full and nothing moves: the stream is starved of sound or picture, and waiting will not mend it. Open it again from here.
            if (!graph.demo && phase == Phase.Playing && e.full && e.stuckMs >= Stuck.REOPEN_MS && restarts < Stuck.RESTARTS) {
                restarts++
                Trace.say("starved: buffer full, stuck ${e.stuckMs} ms. Opening again at ${srcPos().toInt()} s, try $restarts")
                Toast.show("The stream stalled. Starting it again from here.")
                openAgain(srcPos())
            }
            // The player says it plays and holds film in hand, and the picture stands still: a decoder or the sound
            // output has stopped taking data. The player starts again in place. The server is not asked.
            if (!graph.demo && phase == Phase.Playing && e.begun && app.aurora.silo.lounge.Jam.due(e.ready, e.stuckMs, e.bufferedAheadMs, jams, scrubSec != null)) {
                jams++
                Trace.say("jammed ${e.stuckMs} ms: the player is ready and holds ${e.bufferedAheadMs} ms. Starting it again at ${srcPos().toInt()} s, try $jams")
                if (e.unjam()) Toast.show("The picture froze. Starting it again from here.")
            }
            // A film that had begun and stands still: open the stream again from this second. A stream with an index
            // is read again on a fresh connection; one without goes back through the server.
            if (e.playing && e.stuckMs < Stuck.AFTER_MS) { if (calmFrom == 0L) calmFrom = now else if (now - calmFrom >= Stuck.CALM_MS) { reopens = 0; jams = 0 } } else calmFrom = 0L
            if (!graph.demo && phase == Phase.Playing && e.begun && !e.full && Stuck.reopen(e.stuckMs, reopens, e.msSinceLastByte, scrubSec != null)) {
                reopens++
                Trace.say("stalled ${e.stuckMs} ms: ahead=${e.bufferedAheadMs} ms silent=${e.msSinceLastByte} ms. Opening again at ${srcPos().toInt()} s, try $reopens")
                Toast.show("The stream stalled. Opening it again from here.")
                if (!e.reconnect()) openAgain(srcPos())
            }
            // Every try is spent, or the stream never began: say so, and hand the choice to the viewer with focus on it.
            val starvedOut = e.full && restarts >= Stuck.RESTARTS && e.stuckMs >= Stuck.REOPEN_MS + Stuck.ASK_MS
            // The player itself stands still: no new stream mends that, so the tries are skipped and the viewer is told at once.
            val playerStuck = !graph.demo && app.aurora.silo.lounge.PlayerThread.stuck(e.threadSilentMs, e.begun, e.bufferedAheadMs, e.stuckMs)
            if (!graph.demo && phase == Phase.Playing && panel == Panel.None && (playerStuck || starvedOut || Stuck.spent(e.stuckMs, reopens, e.begun))) {
                val cause = LiveStats.stallCause(e.msSinceLastByte, e.throughputKbps, started?.plan?.deliveredKbps, linkKbps(), playerStuck)
                Trace.say("gave up after ${e.stuckMs} ms: tries=$reopens restarts=$restarts begun=${e.begun} ahead=${e.bufferedAheadMs} ms thread silent=${e.threadSilentMs} ms closed players still busy=${PlayerHealth.leftBusy} link=${linkKbps()?.let { "$it kbps" } ?: "not measured"}. $cause")
                val lead = if (e.begun) "The picture stopped, and ${if (reopens + restarts > 0) "opening the stream again did not get it going" else "it has not moved since"}." else if (playerStuck) "" else "The stream has not started."
                controls = false; undoLeft = null; askLeft = null
                // A stuck player's line says the stream arrived: "has not started" before it would say the opposite.
                phase = Phase.Stalled(listOf(lead, cause).filter { it.isNotBlank() }.joinToString(" "), playerStuck)
            }
            // The film moved by itself while the choice was up: back to the film.
            if (phase is Phase.Stalled && e.playing && e.stuckMs < Stuck.AFTER_MS) { Trace.say("the film moved again by itself"); phase = Phase.Playing }
            // The offers count down while playing and freeze while paused.
            if (e.playing) {
                val step = now - lastTick
                undoLeft = undoLeft?.let { it - step }?.takeIf { it > 0 }
                askLeft = askLeft?.let { left -> (left - step).takeIf { it > 0 } ?: null.also { stalls.suppress(120_000) } }
            }
            lastTick = now
            // Paused, and nobody has touched the remote for minutes: the stream goes back, so another screen has it.
            // Play after a quiet pause: a fresh connection now, before the stall watch finds the old one dead.
            if ((e.playing || e.waiting) && pausedFrom != 0L && !graph.demo && phase == Phase.Playing &&
                app.aurora.silo.lounge.Idle.reopen(now - pausedFrom, e.msSinceLastByte)
            ) {
                Trace.say("play after ${(now - pausedFrom) / 1000} s paused, ${(e.msSinceLastByte ?: 0) / 1000} s with no byte: the connection is opened again at once")
                stalls.exempt()
                e.reconnect()
            }
            if (e.playing || e.waiting) pausedFrom = 0L else if (pausedFrom == 0L) pausedFrom = now
            val length = srcDuration()
            if (phase == Phase.Playing && pausedFrom != 0L && app.aurora.silo.lounge.Park.due(
                    now - maxOf(pausedFrom, lastInput), demo = graph.demo, channel = channelId != null, onBreak = breakLeft != null || breakAsk,
                    panelOpen = panel != Panel.None, atEnd = length > 0 && srcPos() >= length - 5,
                )
            ) { park(); break }
            // Every ten seconds while playing; every five minutes while paused, so Silo keeps the session past its 30-minute timeout.
            val going = e.playing || e.waiting
            if (now - lastReport >= if (going) 10_000 else 300_000) { lastReport = now; report(!going) }
            e.error?.let { if ((phase == Phase.Playing || phase is Phase.Stalled) && !tryRecover(e)) phase = Phase.Failed(it) }
        }
    }
    LaunchedEffect(engine?.playing) { engine?.let { report(!it.playing && !it.waiting) } }
    // A pause nobody pressed says why, and the controls show, so Play is one press away.
    LaunchedEffect(engine?.halted) { engine?.halted?.let { Toast.show(it); controls = true; lastInput = System.currentTimeMillis() } }
    // Tell Silo when the first picture shows, so the server owner sees how long starts take.
    LaunchedEffect(engine) {
        val e = engine ?: return@LaunchedEffect
        val s = session ?: return@LaunchedEffect
        snapshotFlow { e.playing && e.positionMs > 0 }.first { it }
        app.aurora.tv.Pulse.firstPicture()
        graph.scope.launch { s.firstFrame(e.stats.videoDecoder) }
    }
    LaunchedEffect(engine, controls, panel) { engine?.liftSubtitles(controls || panel == Panel.Chapters) }
    LaunchedEffect(controls, lastInput, engine?.playing, panel, scrubSec) {
        if (controls && engine?.playing == true && panel == Panel.None && scrubSec == null) { delay(HIDE_AFTER_MS); controls = false }
    }
    LaunchedEffect(engine?.playing, lastInput, panel, phase) {
        if (engine?.playing == false && panel == Panel.None && phase == Phase.Playing && scrubSec == null) {
            delay(10_000); controls = false; pausedInfo = true
        }
    }
    DisposableEffect(Unit) { onDispose { finishSession() } }
    // Leaving the app ends the session cleanly; Fire TV may reclaim memory while away.
    // Leaving the app (Home, or the Fire OS screensaver after a long pause) ends the stream and frees the decoder,
    // but keeps this page. Coming back reopens the stream paused at the same second, as Netflix does.
    var stoppedAt by rememberSaveable { mutableStateOf<Double?>(null) }
    // When the app left, and whether the film was playing or still loading then.
    var stoppedWhen by rememberSaveable { mutableLongStateOf(0L) }
    var stoppedPlaying by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // The film is over and its session closed: nothing to stop, and nothing to reopen on the way back.
        if (phase == Phase.FilmEnd || phase == Phase.SeriesEnd) return@LifecycleEventEffect
        // Parked: the stream is closed already and the place is kept on this page.
        if (phase is Phase.Parked) return@LifecycleEventEffect
        val at = if (engine != null && (phase == Phase.Playing || phase is Phase.Stalled)) srcPos() else req.startAt
        stoppedPlaying = (phase == Phase.Loading && !resumePaused) || engine?.let { it.playing || it.waiting } == true
        stoppedWhen = android.os.SystemClock.elapsedRealtime()
        Trace.say("app stopped: phase=$phase playing=$stoppedPlaying")
        engine?.pause(); finishSession()
        stoppedAt = at ?: -1.0
        phase = Phase.Loading
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        val at = stoppedAt ?: return@LifecycleEventEffect
        stoppedAt = null
        // Gone for a glance (a system dialog, the TV changing mode) while it played: it plays on. Gone for longer: it waits.
        resumePaused = !Away.playsOn(stoppedPlaying, android.os.SystemClock.elapsedRealtime() - stoppedWhen)
        Trace.say("app back after ${android.os.SystemClock.elapsedRealtime() - stoppedWhen} ms: resumePaused=$resumePaused")
        if (resumePaused) PlayGate.hold() else PlayGate.open()
        req = req.copy(startAt = at.takeIf { it >= 0 })
        reopen++
    }

    // ---------------------------------------------------------------- segments and post-play
    val e = engine
    val w = watch
    // Position changes four times a second. It is read only where it is drawn (the scrubber) or through
    // derived flags that change a few times a film, so the whole player doesn't recompose with the clock.
    val pos: () -> Double = { val ee = engine; if (ee != null) ee.positionMs / 1000.0 + offset() else 0.0 }
    val version = started?.playing
    fun seg(v: TimeRange?, fallback: TimeRange?) = v ?: fallback
    val intro = seg(version?.intro, w?.intro)
    val recap = seg(version?.recap, w?.recap)
    // Every marked range in source order. Silo can mark a cold-open recap, two intros or a mid-credits scene;
    // older servers send one range of each kind.
    val segments = remember(version, intro, recap) {
        version?.markerSegments?.filter { it.end > it.start }?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(recap?.let { MarkerSegment("recap", it.start, it.end) }, intro?.let { MarkerSegment("intro", it.start, it.end) })
    }
    // The last credits range is the end credits: the next-episode card handles it. Earlier ones get a Skip button.
    val endCredits = segments.lastOrNull { it.kind == "credits" }
    val credits = endCredits?.let { TimeRange(it.start, it.end) } ?: seg(version?.credits, w?.credits)
    val introMode = graph.features.introSkipMode
    val skip: Pair<MarkerSegment, String>? by remember(segments, introMode) {
        derivedStateOf {
            val p = pos()
            segments.firstOrNull { m -> p >= m.start && p < m.end - 2 && m !== endCredits && !(m.kind == "intro" && introMode == "never") }
                ?.let { m -> m to skipLabel(m.kind) }
        }
    }
    val dur = if (w != null) srcDuration() else 0.0
    val chapters = (version ?: w?.versions?.firstOrNull())?.chapters.orEmpty().filter { it.end > it.start }
    // What Up opens: the chapters, or even steps through a film whose file has none.
    val stops = remember(chapters, dur) { Stops.of(chapters, dur) }
    val tiles = remember(trick) { trick?.let { t -> TilePictures(context.applicationContext, t) { graph.catalog.imageUrl(it) } } }
    // With "keep credits" the next-episode card waits for the last seconds, so post-credit scenes play out.
    val keepCredits = settings.keepCredits
    // Without a marker, Silo's "Next Up opens" setting decides: 30 seconds unless the profile changed it.
    val promptSeconds = graph.features.nextPromptSeconds
    val inCredits by remember(dur, credits, keepCredits, promptSeconds) {
        derivedStateOf { NextUp.open(pos(), dur, credits?.start, promptSeconds, keepCredits) }
    }
    val postPlay = next != null && inCredits && !postPlayDismissed && phase == Phase.Playing

    // ---------------------------------------------------------------- cinema touches
    val isFilm = w != null && !w.isEpisode
    val stinger = remember(w?.id) { w?.takeIf { !it.isEpisode }?.let { Stinger.of(it) } ?: Stinger.None }
    val stingerNote = stinger.note?.takeIf { settings.stingerNotes }
    // A film's credits: from Silo's marker, else its last four minutes.
    val atCredits by remember(dur, credits) { derivedStateOf { dur > 0 && pos() >= (credits?.start ?: maxOf(dur - 240, dur * 0.9)) } }
    LaunchedEffect(w?.id, atCredits, stingerNote) {
        if (atCredits && stingerNote != null) { stingerShown = true; delay(12_000) }
        stingerShown = false
    }
    val breakAt = remember(w?.id, dur, chapters.size, channelId) { if (isFilm && channelId == null && settings.intermission) Intermission.at(dur, chapters) else null }
    val atBreak by remember(breakAt) { derivedStateOf { breakAt != null && pos().let { it >= breakAt && it < breakAt + 20 } } }
    // The break is offered once, for twenty seconds as the film passes its middle.
    LaunchedEffect(w?.id, atBreak) {
        if (atBreak && breakOffered != w?.id && breakLeft == null) { breakOffered = w?.id; breakAsk = true; delay(20_000) }
        breakAsk = false
    }
    LaunchedEffect(breakLeft != null) {
        while (breakLeft != null) {
            delay(1000)
            val left = (breakLeft ?: break) - 1000
            if (left <= 0) { breakLeft = null; engine?.play() } else breakLeft = left
        }
    }
    // Subtitles shown for a jump back go off where the jump began.
    LaunchedEffect(peekUntil, engine) {
        val until = peekUntil ?: return@LaunchedEffect
        snapshotFlow { srcPos() >= until }.first { it }
        // Back to what was on before: nothing, or the forced track.
        subtitle.let { if (it == null || it.forced) engine?.showSubtitle(it) }
        peekUntil = null
    }
    // Sleep timer: the picture dims over the last 45 seconds, then playback stops with the place saved.
    LaunchedEffect(sleepAt) {
        val at = sleepAt ?: run { sleepLeft = null; return@LaunchedEffect }
        while (true) {
            val left = at - System.currentTimeMillis()
            sleepLeft = left.coerceAtLeast(0)
            if (left <= 0) break
            delay(if (left < (SleepTimer.FADE_SECONDS + 2) * 1000L) 200 else 1000)
        }
        engine?.pause()
        Toast.show("Sleep timer: playback stopped. Your place is saved.")
        sleepLeft = null; sleepChoice = null; sleepAt = null
        nav.back()
    }
    LaunchedEffect(channelNote, w?.id) { if (channelNote) { delay(8000); channelNote = false } }
    /** Where the film end page shows: a film that is no channel, shuffle or kids' sleep stop. */
    val filmEndPage = isFilm && channelId == null && req.shuffleId == null && next == null && settings.filmEndPage && sleepChoice != -1 && !incognito && !settings.simpleMode

    // Auto-skip, as the profile asks here or in Silo. Each range skips once, so seeking back into it lets it play.
    LaunchedEffect(skip?.first) {
        val (m, _) = skip ?: return@LaunchedEffect
        val f = graph.features
        val auto = when (m.kind) {
            "intro" -> f.introSkipMode == "always" || (f.introSkipMode != "never" && (settings.skipIntro == "auto" || profile?.autoSkipIntro == true))
            "recap" -> settings.skipRecap == "auto" || profile?.autoSkipRecap == true || f.autoSkipRecap
            // A film with a scene in its credits keeps them.
            "credits" -> f.autoSkipCredits && stinger == Stinger.None
            else -> false
        }
        val k = "${m.kind}@${m.start}"
        if (auto && skipped[k] != true) { skipped[k] = true; seekSource(m.end); skipUndo = m }
    }
    // A skip nobody pressed says so for a few seconds, with a way back.
    LaunchedEffect(skipUndo) { if (skipUndo != null) { delay(AutoSkip.SECONDS * 1000L); skipUndo = null } }
    LaunchedEffect(engine, fit) { engine?.setFit(fit) }
    /** Where the series end page shows: the last episode on the server, played to its end in the usual way. */
    val seriesEndPage = w != null && w.isEpisode && channelId == null && req.shuffleId == null && next == null && settings.filmEndPage && sleepChoice != -1 && !incognito && !settings.simpleMode
    LaunchedEffect(skip != null, controls) { if (skip != null && !controls) skipFocus.focusSoon() }

    fun playNext(auto: Boolean) {
        val n = next ?: return
        // A sleep timer set to the end of this episode stops here.
        if (auto && sleepChoice == -1) { nav.back(); return }
        if (auto) {
            // The wall clock, as the Lounge keeps it: by the hour, and one question a night at bedtime.
            val at = java.time.Instant.ofEpochSecond(graph.lounge.clock()).atZone(java.time.ZoneId.systemDefault())
            val night = StillWatching.nightOf(at.toLocalDate().toEpochDay(), at.hour)
            val bedtime = settings.stillWatchingBedtime
            if (StillWatching.ask(autoplays, System.currentTimeMillis() - lastInput, settings.stillWatchingHours, settings.stillWatchingEpisodes, bedtime, at.hour, graph.lounge.askedNight == night)) {
                if (StillWatching.inNight(bedtime, at.hour)) graph.lounge.askedNight = night
                engine?.pause(); phase = Phase.StillWatching; return
            }
        }
        if (auto) autoplays++ else touch()
        val sid = req.shuffleId
        if (sid == null) { req = PlayRequest(n.id, incognito = incognito); return }
        val from = watch?.id ?: req.contentId
        scope.launch {
            // Advance names the item that played, so a retry after a lost reply moves on only once.
            val sh = runCatching { graph.catalog.advanceShuffle(sid, from) }.getOrNull()
            if (sh == null) { Toast.show("Couldn't reach Silo. Try again."); nav.back(); return@launch }
            shuffle = sh
            req = PlayRequest(sh.current.id, startAt = 0.0, shuffleId = sid, incognito = incognito)
        }
    }

    // Ended: play on or go back to where the person came from.
    val ended by remember(e) { derivedStateOf { e?.ended == true } }
    LaunchedEffect(ended) {
        // Countdown Off, or a profile that never autoplays: the next episode waits for OK.
        val autoNext = settings.nextCountdown > 0 && profile?.autoPlayNext != false && graph.features.autoPlayNext
        if (ended) when {
            channelId != null -> tuneTo(channel)
            sleepChoice == -1 -> nav.back()
            next != null && !postPlayDismissed && autoNext -> playNext(true)
            filmEndPage -> { finishSession(); phase = Phase.FilmEnd }
            // Only when Silo confirms nothing follows: a failed lookup leaves quietly, as before.
            seriesEndPage -> { val last = w?.let { isLastEpisode(graph.catalog, it) }; if (last == true) { finishSession(); phase = Phase.SeriesEnd } else nav.back() }
            else -> nav.back()
        }
    }

    // ---------------------------------------------------------------- keys
    val rootFocus = remember { FocusRequester() }
    fun showControls(focusScrub: Boolean = false) {
        controls = true; touch()
        scope.launch { delay(16); (if (focusScrub) scrubFocus else playFocus).focusSoon() }
    }
    fun togglePause() {
        val en = engine ?: return
        if (en.playing || en.waiting) en.pause() else en.play()
        touch()
    }
    /** The chapters over the film, which plays on. Opened from the bare picture, they give it back when they close. */
    fun openStrip() { stripOverPicture = !controls; panel = Panel.Chapters; touch() }
    fun closeStrip() {
        panel = Panel.None
        if (!stripOverPicture) { showControls(); return }
        controls = false; touch()
        scope.launch { delay(16); (if (skip != null) skipFocus else rootFocus).focusSoon() }
    }
    // Left alone, the strip goes and leaves the film.
    LaunchedEffect(panel, lastInput, engine?.playing) { if (panel == Panel.Chapters && engine?.playing == true) { delay(STRIP_HIDE_MS); closeStrip() } }
    /** Previous: back to the start, and from the first seconds to the episode before. */
    fun previousPressed() {
        val at = watch
        val p = srcPos()
        if (at == null || !at.isEpisode || req.shuffleId != null || p > PreviousKey.WINDOW) { seekSource(0.0); showControls(); return }
        scope.launch {
            val prev = previousEpisodeOf(graph.catalog, at)
            if (prev != null && PreviousKey.press(p, true) == PreviousKey.Does.Previous) { touch(); req = PlayRequest(prev.id, startAt = 0.0, incognito = incognito) }
            else { seekSource(0.0); showControls() }
        }
    }
    fun startBreak() { breakAsk = false; engine?.pause(); controls = false; panel = Panel.None; breakLeft = 10 * 60_000L }
    fun endBreak() { breakLeft = null; engine?.play(); touch(); runCatching { rootFocus.requestFocus() } }
    fun setSleep(minutes: Int?) {
        sleepChoice = minutes
        sleepAt = minutes?.takeIf { it > 0 }?.let { System.currentTimeMillis() + it * 60_000L }
        Toast.show(when (minutes) { null -> "Sleep timer off"; -1 -> "Playback stops when this ${if (watch?.isEpisode == true) "episode" else "film"} ends"; else -> "Playback stops in $minutes minutes" })
    }
    val hasTracks = (started?.playing?.audioTracks?.size ?: 0) > 1 || started?.plan?.subtitle?.inventory?.isNotEmpty() == true || subsOnline || graph.demo

    // Back closes what's open first. On the loading curtain or an error, it leaves at once.
    BackHandler(enabled = phase == Phase.Playing && (breakLeft != null || panel != Panel.None || controls || scrubSec != null || postPlay || undoLeft != null || askLeft != null || (filmEndPage && atCredits))) {
        when {
            breakLeft != null -> endBreak()
            panel == Panel.Chapters -> closeStrip()
            panel != Panel.None -> { panel = Panel.None; showControls() }
            // Back hides an offer without answering it: Restore stays possible from the Playback panel's quality list.
            undoLeft != null -> { undoLeft = null; runCatching { rootFocus.requestFocus() } }
            askLeft != null -> { askLeft = null; stalls.suppress(120_000); runCatching { rootFocus.requestFocus() } }
            scrubSec != null -> { scrubSec = null }
            controls -> { controls = false; runCatching { rootFocus.requestFocus() } }
            // Back in a film's credits: the film end page first, and Back again leaves.
            filmEndPage && atCredits && !postPlay -> { finishSession(); phase = Phase.FilmEnd }
            else -> { postPlayDismissed = true; runCatching { rootFocus.requestFocus() } }
        }
    }
    // Controls that hide themselves hand focus back to the screen, so the next press scrubs or pauses.
    LaunchedEffect(controls, skip == null, breakAsk, breakLeft != null, skipUndo == null) { if (!controls && skip == null && skipUndo == null && !breakAsk && breakLeft == null && undoLeft == null && askLeft == null && phase == Phase.Playing) rootFocus.focusSoon() }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { ev ->
                val code = ev.key.nativeKeyCode
                // A key on the remote is the viewer here: a play from outside goes ahead again.
                PlayGate.open()
                // A jump through the server is opening: more presses move where it lands. OK repeats the jump button pressed.
                val heading = seekingTo
                if (phase == Phase.Loading && heading != null) {
                    val step = when (code) {
                        AKey.KEYCODE_MEDIA_FAST_FORWARD -> graph.features.skipForwardSeconds.toDouble()
                        AKey.KEYCODE_MEDIA_REWIND -> -graph.features.skipBackSeconds.toDouble()
                        AKey.KEYCODE_DPAD_RIGHT -> 10.0
                        AKey.KEYCODE_DPAD_LEFT -> -10.0
                        AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> lastJump
                        else -> null
                    }
                    if (step != null) {
                        if (ev.type == KeyEventType.KeyDown) seekingTo = SeekQueue.add(heading, step, srcDuration())
                        return@onPreviewKeyEvent true
                    }
                }
                // One Back closes a panel, wherever focus sits inside it. The subtitle search steps back through its own pages.
                if (code == AKey.KEYCODE_BACK && phase == Phase.Playing && panel != Panel.None && panel != Panel.FindSubs && breakLeft == null) {
                    if (ev.type == KeyEventType.KeyUp) { if (panel == Panel.Chapters) closeStrip() else { panel = Panel.None; showControls() } }
                    return@onPreviewKeyEvent true
                }
                // OK let go on a clean screen: a short press pauses, and a hold hands the film back at the speed it had.
                if (ev.type == KeyEventType.KeyUp && okDown && (code == AKey.KEYCODE_DPAD_CENTER || code == AKey.KEYCODE_ENTER || code == AKey.KEYCODE_NUMPAD_ENTER)) {
                    val before = heldFrom
                    val held = okHeld
                    okDown = false; okHeld = false; heldFrom = null
                    if (before != null) engine?.changeSpeed(before)
                    else if (!held && phase == Phase.Playing) { togglePause(); showControls() }
                    return@onPreviewKeyEvent true
                }
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // A press while the sleep timer dims the picture means someone is still up.
                if (sleepLeft?.let { it < SleepTimer.FADE_SECONDS * 1000L } == true) {
                    sleepChoice = 15; sleepAt = System.currentTimeMillis() + 15 * 60_000L
                    Toast.show("Still watching. The sleep timer has 15 more minutes.")
                    return@onPreviewKeyEvent true
                }
                touch()
                // During an intermission the remote works the curtain's two buttons; Play ends the break.
                if (breakLeft != null) return@onPreviewKeyEvent when (code) {
                    AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_MEDIA_PLAY -> { endBreak(); true }
                    AKey.KEYCODE_MEDIA_FAST_FORWARD, AKey.KEYCODE_MEDIA_REWIND, AKey.KEYCODE_MEDIA_PAUSE -> true
                    else -> false
                }
                // The chapters stand over the foot of the picture: Down puts them away, Up is where you are.
                if (panel == Panel.Chapters && phase == Phase.Playing && (code == AKey.KEYCODE_DPAD_DOWN || code == AKey.KEYCODE_DPAD_UP)) {
                    if (code == AKey.KEYCODE_DPAD_DOWN && ev.nativeKeyEvent.repeatCount == 0) closeStrip()
                    return@onPreviewKeyEvent true
                }
                val clear = phase == Phase.Playing && panel == Panel.None
                when (code) {
                    // Remotes with their own keys for these: subtitles, stream details, the next and last thing.
                    AKey.KEYCODE_CAPTIONS -> { if (clear && hasTracks) panel = Panel.Audio; true }
                    AKey.KEYCODE_INFO -> { if (clear) panel = Panel.Speed; true }
                    AKey.KEYCODE_CHANNEL_UP, AKey.KEYCODE_PAGE_UP -> if (clear && channelId != null) { surf(true); true } else false
                    AKey.KEYCODE_CHANNEL_DOWN, AKey.KEYCODE_PAGE_DOWN -> if (clear && channelId != null) { surf(false); true } else false
                    AKey.KEYCODE_MEDIA_NEXT -> { if (clear) { if (channelId != null) surf(true) else if (next != null) playNext(false) }; true }
                    AKey.KEYCODE_MEDIA_PREVIOUS -> { if (clear) { if (channelId != null) surf(false) else previousPressed() }; true }
                    AKey.KEYCODE_MEDIA_STOP -> { nav.back(); true }
                    AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_MEDIA_PLAY, AKey.KEYCODE_MEDIA_PAUSE -> {
                        val parked = phase as? Phase.Parked
                        if (parked != null && code != AKey.KEYCODE_MEDIA_PAUSE) carryOn(parked.at)
                        else if (phase == Phase.Playing) { togglePause(); if (!controls) showControls() }
                        true
                    }
                    // No seeking while the stream loads or a panel is open: a hidden seek would land later.
                    AKey.KEYCODE_MEDIA_FAST_FORWARD, AKey.KEYCODE_MEDIA_REWIND -> if (phase != Phase.Playing || engine == null || panel != Panel.None || srcDuration() <= 0) true else {
                        // Silo's rewind and fast-forward intervals, 10 and 30 seconds unless the profile changed them.
                        val step = if (code == AKey.KEYCODE_MEDIA_FAST_FORWARD) graph.features.skipForwardSeconds.toDouble() else -graph.features.skipBackSeconds.toDouble()
                        scrubSec = ((scrubSec ?: srcPos()) + step).coerceIn(0.0, srcDuration()); showControls(focusScrub = true); true
                    }
                    // A panel owns the arrows and OK while it is open, however it was opened: the Info and
                    // subtitles keys open one over a clean screen, with the controls still hidden.
                    // A buffering offer on a clean screen owns the arrows and OK: they reach its two buttons.
                    else -> if (!controls && (undoLeft != null || askLeft != null)) false
                    else if (!controls && phase == Phase.Playing && !postPlay && panel == Panel.None) {
                        when (code) {
                            AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                                // Netflix-style: left or right from a clean screen starts scrubbing.
                                scrubSec = (srcPos() + if (code == AKey.KEYCODE_DPAD_RIGHT) 10.0 else -10.0).coerceIn(0.0, srcDuration())
                                showControls(focusScrub = true); true
                            }
                            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> {
                                if (skip != null || breakAsk || skipUndo != null) false else {
                                    if (ev.nativeKeyEvent.repeatCount == 0) okDown = true
                                    else if (okDown && !okHeld) {
                                        okHeld = true
                                        val en = engine
                                        when {
                                            en == null || !en.playing -> Unit
                                            en.speedLocked -> if (!lockTold) { lockTold = true; Toast.show(SPEED_LOCKED_SHORT) }
                                            else -> { heldFrom = en.speed; en.changeSpeed(SpeedBook.HOLD) }
                                        }
                                    }
                                    true
                                }
                            }
                            // Up: the chapters, while the film plays on. A skip button on screen does not stand in the way.
                            AKey.KEYCODE_DPAD_UP -> when {
                                breakAsk -> false
                                stops.any -> { openStrip(); true }
                                skip == null -> { showControls(); true }
                                else -> false
                            }
                            AKey.KEYCODE_DPAD_DOWN, AKey.KEYCODE_MENU -> { if (skip == null && !breakAsk) { showControls(); true } else false }
                            else -> false
                        }
                    } else false
                }
            }
            .focusRequester(rootFocus).focusable(),
    ) {
        e?.Surface(Modifier.fillMaxSize())

        when (val ph = phase) {
            Phase.Loading -> LoadingCurtain(w, house = House.name(settings.cinemaName, profile?.name), channel = channel,
                joining = req.startAt?.takeIf { channelId != null && it >= 60 }, jumpTo = seekingTo)
            Phase.FilmEnd -> if (w != null) FilmEnd(w, onPlay = { film -> req = PlayRequest(film.playTarget) }, onDone = { nav.back() })
            Phase.SeriesEnd -> if (w != null) SeriesEnd(w, onPlay = { it -> req = PlayRequest(it.playTarget) }, onDone = { nav.back() })
            is Phase.Failed -> FailedCurtain(w, ph.message, onRetry = { val at = if (engine != null) srcPos() else req.startAt; if (at != null) openAgain(at) else reopen++ }, onBack = { nav.back() })
            is Phase.Stalled -> StalledCurtain(w, ph.message,
                canLower = !noLower && session?.canLower == true,
                onRestart = if (ph.playerStuck) ({
                    // Tell the server where the viewer is, then start the app again on this title's page.
                    val at = srcPos(); val s = session
                    Trace.say("the viewer restarts the app at ${at.toInt()} s")
                    scope.launch {
                        kotlinx.coroutines.withTimeoutOrNull(1_500) { withContext(NonCancellable) { runCatching { s?.stop(at, false) } } }
                        PlayerHealth.restart(context, w?.let { android.net.Uri.parse("${app.aurora.tv.Brand.KEY}://item/${it.seriesId ?: it.id}") })
                    }
                }) else null,
                onRetry = { reopens = 0; restarts = 0; Trace.say("the viewer asked for a fresh start"); openAgain(srcPos()) },
                onLower = {
                    reopens = 0; restarts = 0; phase = Phase.Playing
                    val observed = engine?.throughputKbps
                    changeQuality({ s, p -> s.lower(p, observed) }) { r ->
                        Trace.say("lower quality from the choice screen: ${r::class.simpleName}")
                        if (r is QualityChange.Lowered) Toast.show("Quality lowered") else { noLower = true; Toast.show("Can't lower quality for this video") }
                    }
                },
                onBack = { nav.back() })
            Phase.StillWatching -> StillWatching(w, onContinue = { touch(); phase = Phase.Playing; req = PlayRequest(next!!.id, incognito = incognito) }, onBack = { nav.back() })
            is Phase.Parked -> ParkedCurtain(w, ph.at, onPlay = { carryOn(ph.at) }, onBack = { nav.back() })
            Phase.Playing -> Unit
        }

        if (e != null && w != null && phase == Phase.Playing) {
            if (e.buffering) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                // A wait shows as a wait, controls up or not. Only a pause somebody pressed hides the spinner behind the controls.
                if (!controls || e.wantsPlay) Spinner(44.dp)
                // A wait of three seconds or more says where it comes from: the server, the connection or this device.
                if (!graph.demo) WaitNote(e, started?.plan?.deliveredKbps)
            }
            // Below the header while the controls show: the title, the clock and the Incognito line stand there.
            SubtitleFaultNote(e, Modifier.align(Alignment.TopCenter).padding(top = if (controls) 72.dp else 0.dp))

            AnimatedVisibility(controls && panel == Panel.None, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.normal))) {
                Controls(
                    w = w, e = e, pos = pos, dur = dur, scrubSec = scrubSec, trick = trick, next = next,
                    hasTracks = hasTracks,
                    back = graph.features.skipBackSeconds, forward = graph.features.skipForwardSeconds,
                    chapters = chapters,
                    marks = segments.ifEmpty { listOfNotNull(credits?.let { MarkerSegment("credits", it.start, it.end) }) },
                    badges = streamBadges(started, graph.demo),
                    sleep = when { sleepChoice == -1 -> "Stops when this ends"; else -> sleepLeft?.let { "Sleep in ${SleepTimer.label(it)}" } },
                    channel = channel, onSurf = ::surf,
                    playFocus = playFocus, scrubFocus = scrubFocus, backFocus = backFocus, forwardFocus = forwardFocus,
                    onPlayPause = ::togglePause,
                    onJump = { d -> val from = srcPos(); if (seekSource(from + d, jump = d)) refocus = if (d > 0) forwardFocus else backFocus; peekSubtitles(from, from + d); touch() },
                    onScrub = { s -> scrubSec = s?.coerceIn(0.0, dur); touch() },
                    onCommitScrub = { scrubSec?.let { to -> val from = srcPos(); if (seekSource(to)) refocus = scrubFocus; peekSubtitles(from, to) }; scrubSec = null },
                    onPanel = { if (it == Panel.Chapters) openStrip() else { panel = it; touch() } },
                    onStrip = if (stops.any) ::openStrip else null,
                    onNext = { playNext(false) },
                    onBack = { nav.back() },
                )
            }

            modeNote?.let { note ->
                // Under the clock while the controls show.
                Box(Modifier.align(Alignment.TopEnd).padding(top = if (controls) 104.dp else G.safeTop, end = G.safeX).background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    T("Display $note", Type.meta, color = G.ink)
                }
            }

            if (heldFrom != null) Row(Modifier.align(Alignment.TopCenter).padding(top = G.safeTop + 6.dp).background(Color(0xD9000000), RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.speed, 16.dp, G.ink)
                Gap(w = 8.dp)
                T("${SpeedBook.label(SpeedBook.HOLD)} while you hold OK", Type.label, color = G.ink)
            }
            if (incognito && controls && panel == Panel.None) Row(Modifier.align(Alignment.TopCenter).padding(top = G.safeTop + 6.dp).background(Color(0xD9000000), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.eyeOff, 14.dp, G.inkDim)
                Gap(w = 8.dp)
                T("Incognito: not saved to your history", Type.meta, color = G.ink)
            }

            val sk = skip
            if (sk != null && panel == Panel.None && !postPlay) {
                Box(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = if (controls) 150.dp else G.safeBottom + 24.dp)) {
                    PillButton(sk.second, onClick = { skipped["${sk.first.kind}@${sk.first.start}"] = true; seekSource(sk.first.end); touch() }, focusRequester = skipFocus)
                }
            }

            // After an automatic skip: what was skipped, and a way back to it.
            val su = skipUndo
            if (su != null && sk == null && panel == Panel.None && !postPlay && breakLeft == null) {
                Row(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = if (controls) 150.dp else G.safeBottom + 24.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    T(AutoSkip.done(su.kind), Type.label, color = G.ink, shadow = true)
                    PillButton(AutoSkip.undo(su.kind), Icons.restart, onClick = { skipUndo = null; seekSource(su.start); touch() }, focusRequester = skipUndoFocus)
                }
                LaunchedEffect(su, controls) { if (!controls) skipUndoFocus.focusSoon() }
            }

            // The break, offered as the film passes its middle. It waits behind a skip button.
            if (breakAsk && sk == null && su == null && panel == Panel.None && !postPlay && breakLeft == null) {
                Box(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = if (controls) 150.dp else G.safeBottom + 24.dp)) {
                    PillButton("Intermission: take 10 minutes", Icons.clock, onClick = { startBreak() }, focusRequester = breakFocus)
                }
                LaunchedEffect(controls) { if (!controls) breakFocus.focusSoon() }
            }

            if (stingerShown && stingerNote != null && panel == Panel.None && breakLeft == null) {
                Row(Modifier.align(Alignment.TopCenter).padding(top = G.safeTop + 6.dp).background(Color(0xD9000000), RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.reel, 16.dp, G.fair)
                    Gap(w = 8.dp)
                    T(stingerNote, Type.label, color = G.ink)
                }
            }

            val ch = channel
            if (ch != null && channelNote && !controls && panel == Panel.None) ChannelBanner(ch, w, graph.lounge.tune(ch)?.next?.takeIf { it.item.id != w.id })

            if (pausedInfo && !controls && panel == Panel.None && !e.playing && !e.wantsPlay && breakLeft == null) PausedInfo(w)

            // Buffering offers wait behind skip buttons and Next Up, and under any open panel.
            if (sk == null && su == null && !postPlay && !breakAsk && breakLeft == null && panel == Panel.None && (undoLeft != null || askLeft != null)) {
                Column(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = if (controls) 150.dp else G.safeBottom + 24.dp), horizontalAlignment = Alignment.End) {
                    T(if (undoLeft != null) "Quality lowered to stop buffering" else "Playback keeps buffering", Type.label, color = G.ink)
                    Gap(h = 8.dp)
                    if (undoLeft != null) PillButton("Restore quality", onClick = { restoreQuality(); touch() }, focusRequester = undoFocus)
                    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Lower quality", onClick = { askLeft = null; lowerQuality(undo = false); touch() }, focusRequester = undoFocus)
                        PillButton("Keep quality", onClick = { askLeft = null; answered = watch?.id; touch() })
                    }
                }
                // The offer takes focus when it appears, controls up or not: a film that keeps waiting has its controls up.
                LaunchedEffect(undoLeft != null, askLeft != null) { undoFocus.focusSoon() }
            }

            if (postPlay) PostPlay(next!!, seconds = settings.nextCountdown.takeIf { profile?.autoPlayNext != false && graph.features.autoPlayNext } ?: 0, focus = nextFocus, playing = e.playing,
                onPlay = { playNext(false) },
                onAuto = { playNext(true) },
                onCredits = { postPlayDismissed = true; touch(); runCatching { rootFocus.requestFocus() } },
                // A shuffle swaps the title it announced for another pick.
                onAnother = req.shuffleId?.let { sid -> {
                    val n = next
                    if (n != null) scope.launch {
                        val sh = runCatching { graph.catalog.skipShuffle(sid, n.id) }.getOrNull()
                        if (sh == null || sh.next.id == n.id) Toast.show("Nothing else to pick right now.") else { shuffle = sh; next = sh.next.takeIf { it.id != watch?.id }; touch() }
                    }
                } })

            if (liveStats && panel == Panel.None && breakLeft == null) LiveStatsCorner(e, started, Modifier.align(Alignment.TopStart).padding(start = G.safeX, top = if (controls) 112.dp else G.safeTop))

            when (panel) {
                Panel.Audio -> AudioSubtitlePanel(
                    started, subtitle, demoSubs = graph.demo, online = subsOnline && (version ?: w.versions.firstOrNull()) != null,
                    audioPick = audioPick,
                    demoAudio = if (graph.demo) w.versions.firstOrNull()?.audioTracks.orEmpty() else emptyList(),
                    onFind = { panel = Panel.FindSubs },
                    onTiming = if (syncOn && (subtitle?.syncKey != null || (graph.demo && subtitle != null)) && (version ?: w.versions.firstOrNull()) != null) ({ panel = Panel.SubTiming }) else null,
                    onAudio = { idx ->
                        panel = Panel.None; showControls()
                        carryAudio = version?.audioTracks?.getOrNull(idx)
                        // Keep the pick for the rest of the series, here and on other screens.
                        w.seriesId?.takeIf { !graph.demo }?.let { sid -> val t = carryAudio; graph.scope.launch { runCatching { graph.catalog.saveAudioPref(sid, idx, t) } } }
                        // A direct stream carries every audio track: switch here. A transcode needs a new session.
                        if (e.showAudio(idx, version?.audioTracks?.size ?: 0)) audioPick = idx
                        else req = req.copy(startAt = srcPos(), audioTrackIndex = idx)
                    },
                    onSubtitle = { t ->
                        panel = Panel.None; showControls()
                        subtitle = t; carrySub = t; carrySubSet = true; peekUntil = null
                        settings.keepSubsOff(w.seriesId ?: w.id, t == null)
                        w.seriesId?.takeIf { !graph.demo }?.let { sid -> graph.scope.launch { runCatching { graph.catalog.saveSubtitlePref(sid, t) } } }
                        if (!e.showSubtitle(t)) {
                            // The server makes the film anew with these subtitles in the picture: say so before the wait, on a film where that is slow.
                            app.aurora.silo.lounge.BurnIn.note(t?.delivery, started?.plan?.source?.width, started?.plan?.source?.height)?.let { Toast.show(it) }
                            req = req.copy(startAt = srcPos(), subtitleTrackIndex = t?.combinedIndex ?: -1)
                        }
                    },
                )
                Panel.Speed -> PlaybackPanel(
                    e, started, modeNote = currentMode(activity), dvNote = dvNote,
                    part = playbackPart, onPart = { playbackPart = it },
                    onSpeed = { sp ->
                        panel = Panel.None; showControls()
                        if (e.speedLocked && sp != 1f) Toast.show(SPEED_LOCKED_SHORT) else {
                            e.changeSpeed(sp)
                            // Kept for the series: the next episode, tonight or next week, starts at this speed.
                            w.seriesId?.let { sid ->
                                settings.seriesSpeeds = SpeedBook.put(settings.seriesSpeeds, sid, sp)
                                Toast.show(if (sp == 1f) "Normal speed for ${w.seriesTitle ?: "this series"}" else "${SpeedBook.label(sp)} for every episode of ${w.seriesTitle ?: "this series"}")
                            }
                        }
                    },
                    onNight = { e.setNightMode(!e.nightMode) },
                    fit = fit, onFit = { f -> fit = f; settings.pictureFit = f.key; panel = Panel.None; showControls(); Toast.show("Picture: ${f.label}") },
                    live = liveStats, onLive = { liveStats = !liveStats; settings.liveStats = liveStats },
                    // A channel plays what its schedule says, and Kids mode keeps the panel short.
                    versions = if (channelId != null || graph.kids) emptyList() else w.versions,
                    // What Silo says it plays wins: it may have chosen another file than the one asked for.
                    fileId = version?.fileId,
                    onVersion = { v ->
                        panel = Panel.None; touch()
                        Toast.show("Playing ${app.aurora.tv.ui.screens.versionLabel(v)}")
                        req = req.copy(fileId = v.fileId, startAt = srcPos(), audioTrackIndex = null, subtitleTrackIndex = null)
                    },
                    sleep = sleepChoice, sleepLeft = sleepLeft, episode = w.isEpisode, onSleep = { setSleep(it); panel = Panel.None; showControls() },
                    onReport = if (graph.features.issues != null) ({ panel = Panel.Report }) else null,
                    quality = session?.quality ?: "auto", lowered = session?.lowered == true,
                    onQuality = if (graph.demo) null else ({ label ->
                        panel = Panel.None; showControls()
                        val s = session
                        when {
                            s == null -> Unit
                            label == "auto" && s.lowered -> restoreQuality()
                            label == s.quality -> Unit
                            else -> {
                                undoLeft = null; askLeft = null; answered = null
                                val name = started?.plan?.qualities?.firstOrNull { it.label == label }?.name ?: "Auto"
                                changeQuality({ ss, p -> ss.pick(p, label) }) { r ->
                                    Toast.show(if (r is QualityChange.Changed) "Quality: $name" else "Couldn't change the quality. Try again.")
                                }
                            }
                        }
                    }),
                )
                Panel.Report -> ReportProblemPanel(w, fileId = (version ?: w.versions.firstOrNull())?.fileId, positionMs = (srcPos() * 1000).toLong(),
                    sessionId = started?.sessionId?.takeIf { !graph.demo }) { panel = Panel.None; showControls() }
                Panel.Episodes -> EpisodesStrip(w) { id -> panel = Panel.None; touch(); req = PlayRequest(id) }
                Panel.Chapters -> ChaptersStrip(stops, pos, w, tiles) { c -> seekSource(if (c.start > 0) c.start + 0.5 else 0.0); closeStrip() }
                Panel.FindSubs -> FindSubtitlesPanel((version ?: w.versions.firstOrNull())?.fileId.orEmpty(), w) { lang ->
                    panel = Panel.None
                    wantSubLanguage = lang
                    if (graph.demo) { val t = SubtitleTrack("demo-$lang", 99, "srt", lang, null); subtitle = t; e.showSubtitle(t) }
                    else req = req.copy(startAt = srcPos())
                }
                Panel.SubTiming -> SubtitleTimingPanel((version ?: w.versions.firstOrNull())?.fileId.orEmpty(), subtitle?.syncKey ?: subtitle?.trackId.orEmpty(), subtitle) {
                    // The fix applies when the subtitle is served again: pick up the stream where it is.
                    panel = Panel.None; showControls()
                    if (!graph.demo) req = req.copy(startAt = srcPos())
                }
                Panel.None -> Unit
            }

            breakLeft?.let { left -> IntermissionCurtain(w, left, onResume = { endBreak() }, onMore = { breakLeft = left + 5 * 60_000L }) }
        }

        // The sleep timer's last 45 seconds: the picture goes dark by degrees.
        sleepLeft?.let { left ->
            val dim = SleepTimer.dim(left)
            if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim * 0.94f))) {
                T("Sleep timer. Press any button to keep watching.", Type.title, Modifier.align(Alignment.BottomCenter).padding(bottom = G.safeBottom + 30.dp), color = G.ink)
            }
        }
    }
    // Back from a jump through the server, focus sits where the jump was pressed, so the next press jumps again.
    LaunchedEffect(phase) { if (phase == Phase.Playing) { delay(16); val to = refocus; refocus = null; if (to == null || !to.focusSoon()) playFocus.focusSoon() } }
    LaunchedEffect(postPlay) { if (postPlay) { controls = false; nextFocus.focusSoon() } }
}

internal fun skipLabel(kind: String) = when (kind) {
    "intro" -> "Skip Intro"
    "recap" -> "Skip Recap"
    "credits" -> "Skip Credits"
    "preview" -> "Skip Preview"
    else -> "Skip"
}

/** The episode after [w], crossing into the next season when a season ends. */
suspend fun nextEpisodeOf(catalog: Catalog, w: Item): Item? {
    if (!w.isEpisode || w.seriesId == null || w.seasonNumber == null) return null
    return runCatching {
        val last = w.episodeNumberEnd ?: w.episodeNumber ?: 0
        catalog.episodes(w.seriesId!!, w.seasonNumber!!).firstOrNull { (it.episodeNumber ?: 0) > last }
            ?: catalog.seasons(w.seriesId!!).filter { !it.isSpecials }.map { it.number }.filter { it > w.seasonNumber!! }.minOrNull()
                ?.let { catalog.episodes(w.seriesId!!, it).firstOrNull() }
    }.getOrNull()
}

/** The episode before [w], across a season's start. Null for a first episode or a failed lookup. */
suspend fun previousEpisodeOf(catalog: Catalog, w: Item): Item? {
    if (!w.isEpisode || w.seriesId == null || w.seasonNumber == null) return null
    return runCatching {
        PreviousKey.of(w, catalog.episodes(w.seriesId!!, w.seasonNumber!!))
            ?: catalog.seasons(w.seriesId!!).filter { !it.isSpecials }.map { it.number }.filter { it < w.seasonNumber!! }.maxOrNull()
                ?.let { PreviousKey.of(w, emptyList(), catalog.episodes(w.seriesId!!, it)) }
    }.getOrNull()
}

/** True when Silo holds nothing after [w]. Null when the lookup failed, so nobody is told a series is over on a guess. */
suspend fun isLastEpisode(catalog: Catalog, w: Item): Boolean? {
    if (!w.isEpisode || w.seriesId == null || w.seasonNumber == null) return null
    return try {
        val last = w.episodeNumberEnd ?: w.episodeNumber ?: 0
        if (catalog.episodes(w.seriesId!!, w.seasonNumber!!).any { (it.episodeNumber ?: 0) > last }) false
        else catalog.seasons(w.seriesId!!).filter { !it.isSpecials && it.number > w.seasonNumber!! }.none { catalog.episodes(w.seriesId!!, it.number).isNotEmpty() }
    } catch (c: CancellationException) { throw c } catch (e: Exception) { null }
}

/** A length of time in words a screen reader says well: "1 hour 2 minutes 5 seconds". */
internal fun spokenTime(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0).toLong()
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    fun n(v: Long, word: String) = "$v $word" + if (v == 1L) "" else "s"
    return listOfNotNull(n(h, "hour").takeIf { h > 0 }, n(m, "minute").takeIf { m > 0 || h > 0 }, n(sec, "second").takeIf { h == 0L }).joinToString(" ")
}

/** What a screen reader says on the time bar: where the film is, how long it runs, and which keys move it. */
internal fun timeBarLabel(pos: Double, dur: Double): String =
    if (dur > 0) "Time bar. ${spokenTime(pos)} of ${spokenTime(dur)}. Left and Right move through it." else "Time bar. ${spokenTime(pos)} played."

fun clock(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0).toLong()
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

// ---------------------------------------------------------------- controls

@Composable
private fun Controls(
    w: Item, e: Engine, pos: () -> Double, dur: Double, scrubSec: Double?, trick: Trickplay?, next: Item?, hasTracks: Boolean,
    back: Int = 10, forward: Int = 10,
    chapters: List<app.aurora.silo.Chapter>,
    marks: List<MarkerSegment> = emptyList(), badges: List<String> = emptyList(), sleep: String? = null,
    channel: Channel? = null, onSurf: (Boolean) -> Unit = {},
    playFocus: FocusRequester, scrubFocus: FocusRequester, backFocus: FocusRequester? = null, forwardFocus: FocusRequester? = null,
    onPlayPause: () -> Unit, onJump: (Double) -> Unit, onScrub: (Double?) -> Unit, onCommitScrub: () -> Unit,
    onPanel: (Panel) -> Unit, onNext: () -> Unit, onBack: () -> Unit, onStrip: (() -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(230.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))))

        Row(Modifier.padding(start = G.safeX, top = G.safeTop + 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Focusable(onBack, Modifier.size(34.dp), shape = CircleShape, scale = 1.1f, ring = false, label = "Back") { f ->
                Box(Modifier.fillMaxSize().background(if (f) G.focus else Color.Transparent), contentAlignment = Alignment.Center) {
                    Icon(Icons.back, 20.dp, if (f) Color.Black else G.ink)
                }
            }
            Gap(w = 12.dp)
            Column {
                if (channel != null) T("CHANNEL ${channel.number} · ${channel.name.uppercase()}", Type.label, color = G.accent, maxLines = 1)
                if (w.isEpisode) {
                    T(w.seriesTitle ?: "", Type.title, maxLines = 1)
                    T(listOfNotNull(w.episodeLabel, w.title).joinToString("  "), Type.meta, maxLines = 1)
                } else T(w.title, Type.title, maxLines = 1)
            }
        }

        // The wall clock, when this ends at the speed it plays, and what the stream carries.
        Column(Modifier.align(Alignment.TopEnd).padding(top = G.safeTop + 2.dp, end = G.safeX), horizontalAlignment = Alignment.End) {
            val now = java.time.LocalTime.now()
            T(ShowTimes.clock(now.toKotlinLocalTime()), Type.title)
            if (dur > 0) T(ShowTimes.endsAt(now.toKotlinLocalTime(), dur - (scrubSec ?: pos()), e.speed), Type.meta, color = G.ink)
            if (badges.isNotEmpty()) {
                Gap(h = 6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    badges.forEach { b -> T(b, Type.caption, Modifier.background(Color(0x33FFFFFF), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp), color = G.ink, size = 14.sp) }
                }
            }
            if (sleep != null) { Gap(h = 6.dp); Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.moon, 13.dp, G.inkDim); Gap(w = 5.dp); T(sleep, Type.caption, color = G.inkDim) } }
        }

        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = G.safeX, end = G.safeX, bottom = G.safeBottom)) {
            Scrubber(pos(), dur, scrubSec, trick, w, scrubFocus, onScrub, onCommitScrub, chapters, onToggle = onPlayPause, marks = marks, onUp = onStrip)
            Gap(h = 14.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(null, if (e.playing || (e.wantsPlay && e.buffering)) Icons.pause else Icons.play, onClick = onPlayPause, focusRequester = playFocus, label = if (e.playing || (e.wantsPlay && e.buffering)) "Pause" else "Play")
                // The profile's own intervals from Silo, as its rewind and fast-forward keys use.
                JumpButton(back, forward = false, focus = backFocus) { onJump(-back.toDouble()) }
                JumpButton(forward, forward = true, focus = forwardFocus) { onJump(forward.toDouble()) }
                Spacer(Modifier.weight(1f))
                if (w.isEpisode) BarButton("Episodes", Icons.episodes) { onPanel(Panel.Episodes) }
                if (chapters.size > 1 || onStrip != null) BarButton(if (chapters.size > 1) "Chapters" else "Jump to", Icons.grid) { onPanel(Panel.Chapters) }
                if (hasTracks) BarButton("Audio & Subtitles", Icons.subtitles) { onPanel(Panel.Audio) }
                BarButton(if (e.speed == 1f) "Playback" else "${fmtSpeed(e.speed)}×", Icons.speed, always = e.speed != 1f) { onPanel(Panel.Speed) }
                if (next != null) BarButton("Next Episode", Icons.next, always = true, onClick = onNext)
                if (channel != null) {
                    BarButton("Channel guide", Icons.tv, onClick = onBack)
                    BarButton("Next channel", Icons.next, always = true) { onSurf(true) }
                }
            }
        }
    }
}

/**
 * A player bar button that shows its word when focused (or [always]). Icons alone keep an
 * episode's full bar, Episodes to Next Episode, inside the screen.
 */
/** Back or forward by [seconds], drawn as the turning arrow with its number inside: one look for 10, 30 or any interval. */
@Composable
private fun JumpButton(seconds: Int, forward: Boolean, focus: FocusRequester? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier, RoundedCornerShape(8.dp), scale = 1.06f, ring = false, focusRequester = focus, label = "${if (forward) "Forward" else "Back"} $seconds seconds") { f ->
        val fg = if (f) Color.Black else G.ink
        Box(Modifier.background(if (f) G.focus else Color(0x4DF3EFE9)).height(40.dp).width(46.dp), contentAlignment = Alignment.Center) {
            Icon(if (forward) Icons.forward else Icons.restart, 26.dp, fg)
            T("$seconds", Type.caption, Modifier.padding(top = 2.dp), color = fg, size = if (seconds >= 100) 7.sp else 9.sp, weight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun BarButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, always: Boolean = false, onClick: () -> Unit) {
    var f by remember { mutableStateOf(false) }
    PillButton(if (f || always) label else null, icon, onClick = onClick, modifier = Modifier.onFocusChanged { f = it.hasFocus }, label = label)
}

private fun fmtSpeed(s: Float) = if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()

/**
 * The timeline. Focused, left and right move a preview point ten seconds at a
 * time, faster when held; select or a short pause commits the seek.
 */
@Composable
private fun Scrubber(pos: Double, dur: Double, scrubSec: Double?, trick: Trickplay?, w: Item, focus: FocusRequester, onScrub: (Double?) -> Unit, onCommit: () -> Unit, chapters: List<app.aurora.silo.Chapter> = emptyList(), onToggle: () -> Unit = {}, marks: List<MarkerSegment> = emptyList(), onUp: (() -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    var lastPress by remember { mutableLongStateOf(0L) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(scrubSec, lastPress) { if (scrubSec != null) { delay(1200); onCommit() } }
    val shown = scrubSec ?: pos
    val frac = if (dur > 0) (shown / dur).toFloat().coerceIn(0f, 1f) else 0f
    val playedFrac = if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f
    val thick by animateFloatAsState(if (focused) 6f else 4f, label = "scrub-thick")

    Column {
        // The preview rides the line itself, which starts and ends inside the two clocks.
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 70.dp, end = 78.dp).height(if (scrubSec != null) 120.dp else 0.dp)) {
            if (scrubSec != null) {
                val thumbW = 192.dp
                val x = (maxWidth * frac - thumbW / 2).coerceIn(0.dp, maxWidth - thumbW)
                Column(Modifier.offset(x = x).width(thumbW), horizontalAlignment = Alignment.CenterHorizontally) {
                    TrickThumb(trick, (scrubSec * 1000).toLong(), w, Modifier.size(thumbW, 108.dp))
                }
                chapters.lastOrNull { it.start <= scrubSec }?.title?.takeIf { it.isNotBlank() }?.let { name ->
                    T(name, Type.caption, Modifier.offset(x = x).width(thumbW).align(Alignment.BottomStart).padding(bottom = 18.dp), color = G.ink, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.Center, shadow = true)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Time gone on the left, time left on the right: no sum to do in your head.
            T(clock(scrubSec ?: pos), Type.meta, Modifier.width(56.dp), color = G.ink, size = 14.sp, maxLines = 1)
            Gap(w = 14.dp)
            Box(
                Modifier.weight(1f).height(24.dp).focusRequester(focus)
                    .onFocusChanged { focused = it.isFocused; if (!it.isFocused && scrubSec != null) onCommit() }
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (ev.key.nativeKeyCode) {
                            AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                                val now = System.currentTimeMillis()
                                streak = if (now - lastPress < 350) streak + 1 else 0
                                lastPress = now
                                // Held: 10 s steps, then 30 s, then 60 s.
                                val step = when { streak > 20 -> 60.0; streak > 8 -> 30.0; else -> 10.0 }
                                val dir = if (ev.key.nativeKeyCode == AKey.KEYCODE_DPAD_RIGHT) 1 else -1
                                onScrub((scrubSec ?: pos) + dir * step); true
                            }
                            // From the time bar, Up goes on to the chapters.
                            AKey.KEYCODE_DPAD_UP -> if (scrubSec == null && onUp != null) { onUp(); true } else false
                            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER -> { if (scrubSec != null) onCommit() else onToggle(); true }
                            else -> false
                        }
                    }
                    .focusable()
                    .semantics { contentDescription = timeBarLabel(shown, dur) },
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                    val y = size.height / 2
                    val t = thick * density / 2
                    drawLine(Color(0x4DFFFFFF), Offset(0f, y), Offset(size.width, y), t)
                    // Recaps, intros and credits ahead show on the line, so a skip is never a guess.
                    if (dur > 0) marks.forEach { m ->
                        drawLine(Color(0xB3F0B43C), Offset(size.width * (m.start / dur).toFloat().coerceIn(0f, 1f), y), Offset(size.width * (m.end / dur).toFloat().coerceIn(0f, 1f), y), t)
                    }
                    drawLine(G.accentLine, Offset(0f, y), Offset(size.width * playedFrac, y), t)
                    if (scrubSec != null) drawLine(Color(0xB3FFFFFF), Offset(size.width * minOf(frac, playedFrac), y), Offset(size.width * maxOf(frac, playedFrac), y), t)
                    // Chapter starts as small gaps in the line.
                    if (dur > 0) chapters.drop(1).forEach { c ->
                        val cx = size.width * (c.start / dur).toFloat()
                        drawLine(Color(0xCC000000), Offset(cx - 1.5f, y), Offset(cx + 1.5f, y), t + 2f)
                    }
                    val r = if (focused) 8f * density else 6f * density
                    drawCircle(if (focused) Color.White else G.accent, r, Offset(size.width * frac, y))
                }
            }
            Gap(w = 14.dp)
            T("-" + clock((dur - (scrubSec ?: pos)).coerceAtLeast(0.0)), Type.meta, Modifier.width(64.dp), color = G.ink, size = 14.sp, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

/** One trickplay tile, cut out of its sheet. Falls back to the episode still. */
@Composable
private fun TrickThumb(trick: Trickplay?, positionMs: Long, w: Item, modifier: Modifier) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    // Sprite sheets are large (10 x 10 tiles each): keep only the few around the scrub point.
    val sheets = remember(trick) { mutableStateMapOf<Int, ImageBitmap>() }
    val loc = trick?.locate(positionMs)
    LaunchedEffect(loc?.first?.index) {
        val sheet = loc?.first ?: return@LaunchedEffect
        if (sheets.containsKey(sheet.index)) return@LaunchedEffect
        val url = graph.catalog.imageUrl(sheet.url) ?: return@LaunchedEffect
        // Bypass Coil's memory cache: the sheet lives here, and only while it's near the scrub point.
        val req = ImageRequest.Builder(context).data(url).memoryCachePolicy(coil3.request.CachePolicy.DISABLED).build()
        val r = SingletonImageLoader.get(context).execute(req)
        (r as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()?.let { bmp ->
            sheets.keys.filter { kotlin.math.abs(it - sheet.index) > 1 }.forEach { sheets.remove(it) }
            sheets[sheet.index] = bmp
        }
    }
    Box(modifier.background(Color.Black, RoundedCornerShape(4.dp)).padding(2.dp)) {
        val bmp = loc?.let { sheets[it.first.index] }
        if (trick != null && loc != null && bmp != null) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(
                    bmp,
                    srcOffset = IntOffset(loc.second * trick.width, loc.third * trick.height),
                    srcSize = IntSize(trick.width, trick.height),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                )
            }
        } else Art(w.stillUrl ?: w.backdropUrl ?: w.seriesBackdropUrl, Modifier.fillMaxSize())
    }
}

// ---------------------------------------------------------------- overlays

/**
 * The wait before the picture. A film gets the house's name over the door and its
 * certificate, as a cinema would show; a channel says which one this is.
 */
@Composable
private fun LoadingCurtain(w: Item?, house: String? = null, channel: Channel? = null, joining: Double? = null, jumpTo: Double? = null) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (w != null) {
            Art(w.seriesBackdropUrl.takeIf { w.isEpisode } ?: w.backdropUrl, Modifier.fillMaxSize(), placeholder = Color.Black)
            Box(Modifier.fillMaxSize().background(Color(0xB3000000)))
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            val film = w != null && !w.isEpisode
            when {
                channel != null -> { T("CHANNEL ${channel.number} · ${channel.name.uppercase()}", Type.marquee, color = G.accent, size = 30.sp); Gap(h = 10.dp) }
                film && house != null -> {
                    T(house.uppercase(), Type.marquee, color = G.fair, size = 30.sp)
                    T("presents", Type.caption, color = G.inkDim)
                    Gap(h = 10.dp)
                }
            }
            if (w != null) T(if (w.isEpisode) "${w.episodeLabel ?: ""} ${w.title}".trim() else w.title, if (film) Type.headline else Type.title, align = androidx.compose.ui.text.style.TextAlign.Center)
            // A jump in the making says where it lands, and follows each further press.
            if (jumpTo != null) { Gap(h = 4.dp); T("Jumping to ${clock(jumpTo)}", Type.meta, Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }) }
            else if (w != null && film) {
                val line = if (joining != null) "Joining ${(joining / 60).toInt()} minutes in" else House.certificate(w)
                if (line.isNotEmpty()) { Gap(h = 4.dp); T(line, Type.meta) }
            }
            Gap(h = 18.dp)
            Spinner(if (film && (house != null || channel != null)) 30.dp else 48.dp)
        }
    }
}

/** A few seconds after a channel's film starts: which channel, what is on and what follows. */
@Composable
private fun ChannelBanner(channel: Channel, w: Item, next: app.aurora.silo.lounge.Programme?) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))))
        Row(Modifier.padding(start = G.safeX, top = G.safeTop + 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T(channel.number.toString(), Type.marquee, color = G.accent, size = 50.sp)
            Gap(w = 14.dp)
            Column {
                T(channel.name.uppercase(), Type.marquee, size = 24.sp)
                T(w.title + (w.year?.let { "  ($it)" } ?: ""), Type.title, maxLines = 1)
                if (next != null) T("Next at ${app.aurora.tv.ui.screens.wallClock(next.start)}: ${next.item.title}", Type.meta, maxLines = 1)
            }
        }
    }
}

/** The break in a long film: a curtain, a clock counting down, and the film waiting where it stopped. */
@Composable
private fun IntermissionCurtain(w: Item, leftMs: Long, onResume: () -> Unit, onMore: () -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF4A0D12), Color(0xFF1C0507)))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("INTERMISSION", Type.marquee, color = Color(0xFFF3E9D2), size = 84.sp)
            T(w.title, Type.title, color = Color(0xFFE8C9A0))
            Gap(h = 18.dp)
            T(clock(leftMs / 1000.0), Type.marquee, size = 50.sp)
            T("The film starts again at ${ShowTimes.clock(java.time.LocalTime.now().plusSeconds(leftMs / 1000).toKotlinLocalTime())}", Type.meta)
            Gap(h = 22.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Back to the film", Icons.play, onClick = onResume, focusRequester = fr)
                PillButton("5 more minutes", Icons.plus, onClick = onMore)
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

/**
 * A film's last page: a thumb for it, and a second feature picked to follow it, with the
 * time that one would end if started now.
 */
@Composable
private fun FilmEnd(w: Item, onPlay: (Item) -> Unit, onDone: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var rating by remember(w.id) { mutableStateOf(app.aurora.tv.ui.screens.thumbOf(w.userRating)) }
    var second by remember(w.id) { mutableStateOf<Pair<Item, String>?>(null) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(w.id) {
        second = runCatching { SecondFeature.pick(w, graph.lounge.films()) }.getOrNull()
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Art(w.backdropUrl, Modifier.fillMaxSize(), placeholder = Color.Black)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF2000000), Color(0xCC000000), Color(0x99000000)))))
        Row(Modifier.fillMaxSize().padding(start = G.safeX + 24.dp, end = G.safeX, top = G.safeTop, bottom = G.safeBottom), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T("THE END", Type.marquee, color = G.fair, size = 30.sp)
                T(w.title, Type.headline, maxLines = 2)
                Gap(h = 6.dp)
                T(if (rating == null) "How was it?" else "Rated. Your picks lean this way from now on.", Type.title)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    app.aurora.tv.ui.screens.Thumb.entries.forEachIndexed { i, t ->
                        val icon = when (t) { app.aurora.tv.ui.screens.Thumb.Down -> Icons.thumbDown; app.aurora.tv.ui.screens.Thumb.Up -> Icons.thumbUp; else -> Icons.thumbsTwo }
                        PillButton(t.label, icon, active = t == rating, focusRequester = if (i == 1) fr else null, onClick = {
                            val before = rating
                            // The same thumb again takes the rating back.
                            val now = t.takeIf { it != before }
                            rating = now
                            scope.launch { runCatching { graph.catalog.setRating(w.id, now?.score); graph.forgetDiscovery() }.onFailure { rating = before; Toast.show("Couldn't save the rating. Try again.") } }
                        })
                    }
                }
                Gap(h = 10.dp)
                PillButton("Done", onClick = onDone)
            }
            second?.let { (film, why) ->
                Gap(w = 30.dp)
                Column(Modifier.width(300.dp).background(Color(0xE6141210), RoundedCornerShape(10.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("SECOND FEATURE", Type.label, color = G.fair)
                    Row {
                        Art(film.posterUrl, Modifier.width(92.dp).height(138.dp))
                        Gap(w = 12.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            T(film.title, Type.title, maxLines = 3)
                            T(listOfNotNull(film.year?.toString(), app.aurora.tv.ui.components.runtimeText(film.totalSeconds).ifEmpty { null }).joinToString(" · "), Type.caption, color = G.inkDim)
                            T(why, Type.caption, color = G.ink, maxLines = 2)
                        }
                    }
                    if (film.totalSeconds > 0) T("Start now: " + ShowTimes.endsAt(java.time.LocalTime.now().toKotlinLocalTime(), film.totalSeconds).replaceFirstChar { it.lowercase() }, Type.meta)
                    PillButton("Play ${film.title}", Icons.play, onClick = { onPlay(film) })
                }
            }
        }
    }
    LaunchedEffect(w.id) { fr.focusSoon() }
}

/** The last episode on the server has played: say so plainly, and put what else is on the go one press away. */
@Composable
private fun SeriesEnd(w: Item, onPlay: (Item) -> Unit, onDone: () -> Unit) {
    val graph = LocalGraph.current
    var deck by remember(w.id) { mutableStateOf<List<Item>?>(null) }
    val first = remember { FocusRequester() }
    val done = remember { FocusRequester() }
    LaunchedEffect(w.id) { deck = runCatching { OnDeck.pick(graph.catalog.home(), w.seriesId) }.getOrDefault(emptyList()) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Art(w.seriesBackdropUrl ?: w.backdropUrl ?: w.stillUrl, Modifier.fillMaxSize(), placeholder = Color.Black)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF2000000), Color(0xD9000000), Color(0xA6000000)))))
        Column(Modifier.fillMaxSize().padding(start = G.safeX + 24.dp, end = G.safeX, top = G.safeTop, bottom = G.safeBottom), verticalArrangement = Arrangement.Center) {
            T("ALL CAUGHT UP", Type.marquee, color = G.fair, size = 30.sp)
            Gap(h = 6.dp)
            T(w.seriesTitle ?: w.title, Type.headline, maxLines = 2)
            Gap(h = 6.dp)
            T(listOfNotNull(w.episodeLabel, "was the last episode on this server.").joinToString(" ").replaceFirstChar { it.uppercase() }, Type.title, color = G.inkDim)
            val d = deck
            if (!d.isNullOrEmpty()) {
                Gap(h = 26.dp)
                T("ON THE GO", Type.label, color = G.fair)
                Gap(h = 10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    d.forEachIndexed { i, it ->
                        Column(Modifier.width(188.dp)) {
                            Focusable({ onPlay(it) }, Modifier.fillMaxWidth().height(106.dp), RoundedCornerShape(G.cardRadius), focusRequester = if (i == 0) first else null,
                                label = "Play ${it.seriesTitle ?: it.title}") { _ ->
                                Art(it.stillUrl ?: it.backdropUrl ?: it.seriesBackdropUrl, Modifier.fillMaxSize())
                                val frac = if (it.totalSeconds > 0) (it.resumeSeconds / it.totalSeconds).toFloat().coerceIn(0f, 1f) else 0f
                                if (frac > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x66FFFFFF))) {
                                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(G.accentLine))
                                }
                            }
                            Gap(h = 6.dp)
                            T(it.seriesTitle ?: it.title, Type.label, maxLines = 1)
                            T(listOfNotNull(it.episodeLabel, if (it.resumeSeconds > 0) "Resume" else if (it.isEpisode) "Next episode" else null).joinToString(" · "), Type.caption, color = G.inkDim, maxLines = 1)
                        }
                    }
                }
            }
            Gap(h = 26.dp)
            PillButton("Done", onClick = onDone, focusRequester = done)
        }
    }
    LaunchedEffect(deck) { val d = deck ?: return@LaunchedEffect; (if (d.isEmpty()) done else first).focusSoon() }
}

/**
 * One line at the top about the chosen subtitle file: still being prepared by the server, empty, or not loaded.
 * It stays for twelve seconds. Without it the panel shows a tick and the screen shows nothing.
 */
@Composable
private fun SubtitleFaultNote(e: Engine, modifier: Modifier) {
    val fault = e.subtitleNote
    var shown by remember(e) { mutableStateOf<String?>(null) }
    LaunchedEffect(fault) { shown = fault; if (fault != null) { delay(12_000); shown = null } }
    shown?.let {
        T(it, Type.label, modifier.padding(top = 40.dp).background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = G.ink, maxLines = 2)
    }
}

/** Under the spinner once a wait has lasted: one line on why the film waits. Gone the moment it plays. */
@Composable
private fun WaitNote(e: Engine, needKbps: Int?) {
    var note by remember(e) { mutableStateOf<String?>(null) }
    LaunchedEffect(e) {
        var since: Long? = null
        while (true) {
            delay(500)
            val now = android.os.SystemClock.elapsedRealtime()
            if (!e.waiting) {
                since?.let { if (now - it >= LiveStats.WAIT_NOTE_MS) Trace.say("wait over after ${now - it} ms") }
                since = null; note = null; continue
            }
            val from = since ?: now.also { since = it }
            val before = note
            note = if (now - from >= LiveStats.WAIT_NOTE_MS) LiveStats.waitReason(e.bufferedAheadMs, e.msSinceLastByte, e.throughputKbps, needKbps) else null
            if (now - from >= LiveStats.WAIT_NOTE_MS && (note != before || (now - from) % 5_000 < 500)) {
                Trace.say("waiting ${now - from} ms: ahead=${e.bufferedAheadMs} ms silent=${e.msSinceLastByte} ms flowing=${e.throughputKbps} kbps needs=$needKbps kbps")
            }
        }
    }
    note?.let {
        T(it, Type.label, Modifier.padding(top = 14.dp).background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 14.dp, vertical = 8.dp), color = G.ink, maxLines = 1)
    }
}

/** Stream figures in a corner, read again each second. It takes no focus and never covers the middle of the picture. */
@Composable
private fun LiveStatsCorner(e: Engine, started: StartedPlayback?, modifier: Modifier) {
    var beat by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); beat++ } }
    val st = e.stats
    val rows = remember(beat, st, started) {
        listOfNotNull(
            started?.plan?.deliveryLabel?.let { "Delivery" to it },
            st.video?.let { "Video" to it },
            st.audio?.let { "Audio" to it },
            LiveStats.mbps(started?.plan?.deliveredKbps)?.let { "Needs" to it },
            LiveStats.mbps(e.throughputKbps)?.let { "Network" to it },
            "Buffer" to LiveStats.buffer(e.bufferedAheadMs),
            "Dropped" to "${st.droppedFrames} frames",
            "Speed" to SpeedBook.label(e.speed),
        )
    }
    Column(modifier.background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEach { (k, v) ->
            Row {
                T(k, Type.caption, Modifier.width(88.dp), color = G.inkDim)
                T(v, Type.caption, color = G.ink, maxLines = 1)
            }
        }
    }
}

/** What the stream carries, for the corner of the controls, in the names on the box: "4K", "Dolby Vision", "Dolby Digital+", "Direct play". */
private fun streamBadges(started: StartedPlayback?, demo: Boolean): List<String> {
    if (demo) return listOf("4K", "Dolby Vision", "Dolby Digital+", "Direct play")
    val plan = started?.plan ?: return emptyList()
    val src = plan.source
    val wide = src?.width ?: 0
    val tall = src?.height ?: 0
    val range = src?.dynamicRange.orEmpty().lowercase()
    return listOfNotNull(
        when { wide >= 3000 || tall >= 2000 -> "4K"; wide >= 1200 || tall >= 700 -> "HD"; wide > 0 || tall > 0 -> "SD"; else -> null },
        when { src?.dolbyVisionProfile != null || range.contains("dolby") || range == "dv" -> "Dolby Vision"; src?.hdr10Plus == true -> "HDR10+"; range.contains("hdr") || range.contains("pq") -> "HDR"; range.contains("hlg") -> "HLG"; else -> null },
        when (src?.audioCodec?.lowercase()) { "truehd" -> "TrueHD"; "eac3" -> "Dolby Digital+"; "ac3" -> "Dolby Digital"; "dts", "dca" -> "DTS"; "aac" -> "AAC"; "flac" -> "FLAC"; "opus" -> "Opus"; null, "" -> null; else -> src?.audioCodec?.uppercase() },
        plan.deliveryLabel.takeIf { it.isNotBlank() },
    )
}

@Composable
private fun FailedCurtain(w: Item?, message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xF0000000)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T("Can't play ${w?.let { titleInFull(it) } ?: "this title"}", Type.headline, align = androidx.compose.ui.text.style.TextAlign.Center)
            T(message, Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Try again", onClick = onRetry, focusRequester = fr)
                PillButton("Back", onClick = onBack)
            }
        }
    }
    LaunchedEffect(message) { fr.focusSoon() }
    // One Back leaves, wherever focus sits. A Cube showed this screen with focus on neither button after one Back.
    BackHandler { onBack() }
}

/** Shown after a long pause, once the stream is back with the server. One press plays on from the same second. */
@Composable
internal fun ParkedCurtain(w: Item?, at: Double, onPlay: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xF0000000)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T(w?.let { titleInFull(it) } ?: "Paused", Type.headline, align = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            T(parkedLine(at), Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Play on from ${clock(at)}", Icons.play, onClick = onPlay, focusRequester = fr)
                PillButton("Back", onClick = onBack)
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

/** Why the film is not on screen after a long pause, in one plain line. */
internal fun parkedLine(at: Double): String =
    "Paused at ${clock(at)} for more than ${app.aurora.silo.lounge.Park.AFTER_MS / 60_000} minutes. Your place is kept, and the stream is free for another screen in the meantime."

/** The sound tracks of the file which plays: Silo sometimes serves another version than the one asked for. */
internal fun soundTracks(st: StartedPlayback): Int =
    st.playing.audioTracks.size

/** Surround turned into stereo by the server, in one line for the stream panel. See [app.aurora.silo.lounge.SoundPick.stereoNote]. */
internal fun stereoNote(st: StartedPlayback, playedChannels: Int?): String? {
    val file = st.playing
    val at = st.plan.selectedTracks?.audio?.index ?: file.effectiveAudioTrackIndex ?: file.audioTracks.indexOfFirst { it.default }
    // The player names the channels once its decoder has the format. Until then the plan's own figure stands.
    return app.aurora.silo.lounge.SoundPick.stereoNote(file.audioTracks.getOrNull(at)?.channels, playedChannels ?: st.plan.effectiveRecipe?.audioChannels, st.plan.delivery)
}

/**
 * The sound track to select as the film starts. See [app.aurora.silo.lounge.SoundPick].
 *
 * With [device] given, a Dolby track beside a lossless one plays in its place wherever that reaches the output
 * with more channels than the app's own decoder gives ([app.aurora.silo.lounge.OwnSound.twin]). A track picked
 * [byHand] is never replaced.
 */
internal fun soundAtStart(st: StartedPlayback, device: app.aurora.silo.DeviceProfile? = null, byHand: Boolean = false): Int? {
    val named = app.aurora.silo.lounge.SoundPick.at(st.plan.selectedTracks?.audio?.index, st.plan.delivery, soundTracks(st)) ?: return null
    if (device == null || byHand) return named
    return app.aurora.silo.lounge.OwnSound.twin(st.playing.audioTracks, named, device.pcmChannels, device::playsSoundPlainly, device::passesSound) ?: named
}

/**
 * A title as a viewer would name it. An episode's own name alone says little ("Episode 7 has stopped"):
 * it goes after its series and number.
 */
internal fun titleInFull(w: Item): String {
    val series = w.seriesTitle?.takeIf { it.isNotBlank() && w.isEpisode } ?: return w.title
    return listOfNotNull(series, w.episodeLabel, w.title.takeIf { it.isNotBlank() && it != series }).joinToString(" · ")
}

/** "episode" or "film", for a line about [next]. Some lists name an episode without its type: its series or number tells. */
internal fun kindWord(next: Item): String = if (next.isEpisode || next.seriesId != null || next.episodeNumber != null) "episode" else "film"

/**
 * The film stands and the player has no try left. It says so, says which side is slow when the figures tell,
 * and puts focus on a fresh start. The picture stays behind it: the stream is still open.
 */
@Composable
internal fun StalledCurtain(w: Item?, message: String, canLower: Boolean, onRetry: () -> Unit, onLower: () -> Unit, onBack: () -> Unit, onRestart: (() -> Unit)? = null) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xD9000000)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(620.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T("${w?.let { titleInFull(it) } ?: "This title"} has stopped", Type.headline, align = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            T(message, Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // A stuck player is not mended by a new stream: the restart comes first, and takes the focus.
                if (onRestart != null) PillButton("Restart the app", onClick = onRestart, focusRequester = fr)
                PillButton("Try again", onClick = onRetry, focusRequester = if (onRestart == null) fr else null)
                if (canLower) PillButton("Lower quality", onClick = onLower)
                PillButton("Back", onClick = onBack)
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
private fun StillWatching(w: Item?, onContinue: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000)), contentAlignment = Alignment.CenterStart) {
        Column(Modifier.padding(start = G.safeX + 40.dp).width(480.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            T("Are you still watching${w?.seriesTitle?.let { " $it" } ?: ""}?", Type.headline)
            T("Playback paused so episodes don't play to an empty room.", Type.body)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Continue watching", Icons.play, onClick = onContinue, focusRequester = fr)
                PillButton("Back to browse", onClick = onBack)
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

/** Next episode card with a filling countdown. Plays itself when the profile allows. */
@Composable
private fun PostPlay(next: Item, seconds: Int, focus: FocusRequester, playing: Boolean = true, onPlay: () -> Unit, onAuto: () -> Unit, onCredits: () -> Unit, onAnother: (() -> Unit)? = null) {
    val autoPlay = seconds > 0
    var left by remember(next.id) { mutableIntStateOf(seconds) }
    // Paused during the credits: the countdown waits too.
    LaunchedEffect(next.id, autoPlay, playing) {
        if (!autoPlay || !playing) return@LaunchedEffect
        while (left > 0) { delay(1000); left-- }
        onAuto()
    }
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = G.safeBottom + 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
        ) {
            if (onAnother != null) PillButton("Pick another", Icons.shuffle, onClick = onAnother)
            PillButton("Watch credits", onClick = onCredits)
            Column(Modifier.width(260.dp).background(Color(0xE6141210), RoundedCornerShape(8.dp)).padding(10.dp)) {
                Box(Modifier.fillMaxWidth().height(134.dp)) {
                    Art(next.stillUrl ?: next.backdropUrl ?: next.seriesBackdropUrl, Modifier.fillMaxSize())
                }
                Gap(h = 8.dp)
                T("${next.episodeLabel ?: ""}  ${next.title}".trim(), Type.label, maxLines = 1)
                Gap(h = 8.dp)
                val frac = if (autoPlay) 1f - left / seconds.toFloat() else 0f
                Focusable(onPlay, Modifier.fillMaxWidth().height(40.dp), RoundedCornerShape(6.dp), scale = 1.03f, ring = false, focusRequester = focus) { f ->
                    Box(Modifier.fillMaxSize().background(if (f) Color(0xCCFFFFFF) else Color(0x40FFFFFF)))
                    Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(Color.White))
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.play, 16.dp, Color.Black)
                        Gap(w = 6.dp)
                        val what = kindWord(next)
                        T(if (autoPlay) "Next $what in $left" else "Play next $what", Type.label, color = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
internal fun AudioSubtitlePanel(
    started: StartedPlayback?, current: SubtitleTrack?, demoSubs: Boolean = false, online: Boolean = false, audioPick: Int? = null, onFind: () -> Unit = {},
    demoAudio: List<app.aurora.silo.AudioTrack> = emptyList(),
    onTiming: (() -> Unit)? = null,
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
    val first = TrackFocus.first(audio.size, subIndex)
    val audioList = androidx.compose.foundation.lazy.rememberLazyListState((activeAudio - 4).coerceAtLeast(0))
    val subList = androidx.compose.foundation.lazy.rememberLazyListState((subIndex - 3).coerceAtLeast(0))
    Box(Modifier.fillMaxSize().background(Color(0xD9000000))) {
        Row(Modifier.align(Alignment.TopCenter).fillMaxHeight().padding(top = G.safeTop + 24.dp, start = 80.dp, end = 80.dp), horizontalArrangement = Arrangement.spacedBy(60.dp)) {
            Column(Modifier.width(340.dp)) {
                T("Audio", Type.title); Gap(h = 8.dp)
                if (audio.isEmpty()) T("Original", Type.meta)
                androidx.compose.foundation.lazy.LazyColumn(state = audioList, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 60.dp)) {
                    items(audio.size) { i ->
                        val a = audio[i]
                        val described = listOfNotNull(a.title).any { t -> AUDIO_DESCRIPTION.containsMatchIn(t) }
                        val original = started?.watch?.originalLanguage?.let { o -> a.language?.let { l -> sameLang(o, l) } } == true
                        val label = listOfNotNull(langName(a.language).takeIf { described } ?: TrackNames.plainTitle(a.title) ?: langName(a.language), "Original".takeIf { original && !described }, "Audio description".takeIf { described }).joinToString(" · ")
                        TrackRow(label.ifBlank { "Track ${i + 1}" }, TrackNames.audioDetail(a, audio.size > 1), i == activeAudio, if (first == TrackFocus.Row.Audio && i == activeAudio) fr else null) { if (i != activeAudio) onAudio(i) }
                    }
                }
            }
            Column(Modifier.width(340.dp)) {
                T("Subtitles", Type.title); Gap(h = 8.dp)
                OptionRow("Off", current == null, if (first == TrackFocus.Row.Off) fr else null) { onSubtitle(null) }
                androidx.compose.foundation.lazy.LazyColumn(state = subList, verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(top = 4.dp, bottom = 60.dp)) {
                    items(subs.size) { i ->
                        val s = subs[i]
                        TrackRow(subtitleName(s), TrackNames.subtitleDetail(s, subs.size > 1), current?.trackId == s.trackId, if (first == TrackFocus.Row.Subtitle && current?.trackId == s.trackId) fr else null) { onSubtitle(s) }
                    }
                    if (onTiming != null) item { Gap(h = 8.dp); OptionRow("Subtitles early or late?", false, null, onClick = onTiming) }
                    if (online || demoSubs) item { Gap(h = 8.dp); OptionRow("Find subtitles online", false, null, onClick = onFind) }
                    // Why there is nothing more to find: the server, not the TV, fetches subtitles (0.47).
                    else item { Gap(h = 10.dp); T(MORE_SUBS_OFF, Type.caption, color = G.inkDim, maxLines = 4) }
                }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

/** Track titles that mark a described-video mix. Silo has no flag for it, so the name decides. */
private val AUDIO_DESCRIPTION = Regex("""\b(audio[ -]?descri|described video|descriptive|AD)\b""", RegexOption.IGNORE_CASE)

/** The next episode's audio track that matches the one picked: same language, then the same name or channel count. */
internal fun matchAudio(list: List<app.aurora.silo.AudioTrack>, want: app.aurora.silo.AudioTrack): Int? {
    val lang = want.language ?: return null
    val same = list.withIndex().filter { (_, a) -> a.language?.let { sameLang(it, lang) } == true }
    return (same.firstOrNull { it.value.title != null && it.value.title == want.title }
        ?: same.firstOrNull { it.value.channels == want.channels }
        ?: same.firstOrNull())?.index
}

/** The next episode's subtitle that matches the one picked: same language, forced and SDH flags, then the same label. */
internal fun matchSubtitle(list: List<SubtitleTrack>, want: SubtitleTrack): SubtitleTrack? {
    val lang = want.language ?: return list.firstOrNull { it.label != null && it.label == want.label }
    val same = list.filter { s -> s.language?.let { sameLang(it, lang) } == true }
    return same.firstOrNull { it.forced == want.forced && it.hearingImpaired == want.hearingImpaired && it.label == want.label }
        ?: same.firstOrNull { it.forced == want.forced && it.hearingImpaired == want.hearingImpaired }
        ?: same.firstOrNull { it.forced == want.forced }
}

/** "en" and "eng" are the same language. */
private fun sameLang(a: String, b: String): Boolean {
    fun iso3(x: String) = runCatching { java.util.Locale.forLanguageTag(x).isO3Language }.getOrNull()?.ifEmpty { null } ?: x.lowercase()
    return iso3(a) == iso3(b)
}

/** English name of a language code: two letters (en), three (eng, fre, ger) or a full tag (pt-BR). */
internal fun langName(code: String?): String? {
    val c = code?.trim()?.takeIf { it.isNotBlank() && !it.equals("und", true) } ?: return null
    val base = c.substringBefore('-').substringBefore('_').lowercase()
    val two = when {
        base.length == 3 -> BIBLIOGRAPHIC[base] ?: java.util.Locale.getISOLanguages().firstOrNull { l ->
            runCatching { java.util.Locale.forLanguageTag(l).isO3Language }.getOrNull() == base
        } ?: base
        else -> base
    }
    val name = java.util.Locale.forLanguageTag(two).getDisplayLanguage(java.util.Locale.ENGLISH)
    return name.takeIf { it.isNotBlank() && !it.equals(two, true) } ?: c.uppercase()
}

/** ISO 639-2 bibliographic codes, which Java does not know, mapped to their two-letter codes. */
private val BIBLIOGRAPHIC = mapOf(
    "fre" to "fr", "ger" to "de", "dut" to "nl", "chi" to "zh", "cze" to "cs", "gre" to "el", "per" to "fa",
    "rum" to "ro", "slo" to "sk", "ice" to "is", "mac" to "mk", "may" to "ms", "bur" to "my", "arm" to "hy",
    "baq" to "eu", "geo" to "ka", "tib" to "bo", "wel" to "cy", "alb" to "sq",
)

/** Names a file format, not a track: "subrip", "SRT", "hdmv_pgs_subtitle", a file name. */
private fun isFormatName(label: String, codec: String?): Boolean {
    val l = label.trim().lowercase()
    return l.replace(' ', '_') in FORMAT_NAMES || (codec != null && l == codec.lowercase()) ||
        Regex(".+\\.(srt|ass|ssa|vtt|sub|idx|sup|smi)$").matches(l)
}

private val FORMAT_NAMES = setOf(
    "subrip", "srt", "ass", "ssa", "webvtt", "vtt", "pgs", "hdmv_pgs_subtitle", "pgssub", "dvd_subtitle", "dvdsub", "vobsub",
    "dvb_subtitle", "dvbsub", "mov_text", "tx3g", "text", "ttml", "sami", "smi", "microdvd", "eia_608", "subtitle", "subtitles", "sub", "idx",
)

/**
 * What the subtitle menu calls a track: its language first, then a label only when the label says
 * something the language doesn't (SDH, Commentary, Signs). A label that is just the format
 * ("subrip") or the language again is dropped.
 */
internal fun subtitleName(s: app.aurora.silo.SubtitleTrack): String {
    val lang = langName(s.language)
    val label = s.label?.trim()?.takeIf { l ->
        l.isNotEmpty() && !isFormatName(l, s.codec) && (lang == null || !l.equals(lang, true)) && !l.equals(s.language, true)
    }
    val base = when {
        lang != null && label != null -> if (label.startsWith(lang, true)) label else "$lang · $label"
        lang != null -> lang
        label != null -> label
        else -> "Unknown language"
    }
    return listOfNotNull(base, "Forced".takeIf { s.forced }, "CC".takeIf { s.hearingImpaired }).joinToString(" · ")
}

@Composable
fun OptionRow(label: String, selected: Boolean, fr: FocusRequester? = null, toggle: Boolean = false, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(6.dp), scale = 1f, ring = false, focusRequester = fr, label = if (toggle) "$label, ${if (selected) "on" else "off"}" else null) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(22.dp)) { if (selected) Icon(Icons.check, 16.dp, if (f) Color.Black else G.ink) }
            T(label, Type.label, modifier = Modifier.weight(1f, fill = !toggle), color = if (f) Color.Black else if (selected) G.ink else G.inkDim, maxLines = 2)
            // A switch says which way it stands: a missing tick alone reads as a plain button.
            if (toggle) { Gap(w = 16.dp); T(if (selected) "On" else "Off", Type.label, color = if (f) Color(0xB3000000) else if (selected) G.ink else G.muted) }
        }
    }
}

/** A track with what it is made of on a second line: "English" over "Dolby Digital+ · 5.1 · Default". */
@Composable
private fun TrackRow(label: String, detail: String, selected: Boolean, fr: FocusRequester? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(6.dp), scale = 1f, ring = false, focusRequester = fr) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(22.dp)) { if (selected) Icon(Icons.check, 16.dp, if (f) Color.Black else G.ink) }
            Column {
                T(label, Type.label, color = if (f) Color.Black else if (selected) G.ink else G.inkDim, maxLines = 1)
                if (detail.isNotEmpty()) T(detail, Type.caption, color = if (f) Color(0xB3000000) else G.muted, maxLines = 1, size = 14.sp)
            }
        }
    }
}

/** The parts of the Playback panel, in the order they are listed. */
enum class PlaybackPart(val label: String) {
    Speed("Playback speed"), Quality("Quality"), Picture("Picture"), Version("Version"), Sleep("Sleep timer"), Sound("Sound"), Stream("Stream"), Report("Report a problem")
}

/** What each part of the panel stands at now, said in a word or two beside its name. */
internal fun playbackValue(
    part: PlaybackPart, speed: Float, quality: String, lowered: Boolean, fit: String, version: String?, sleep: Int?, sleepLeft: Long?, episode: Boolean, night: Boolean, delivery: String?,
): String = when (part) {
    PlaybackPart.Speed -> if (abs(speed - 1f) < 0.01f) "Normal" else "${fmtSpeed(speed)}×"
    PlaybackPart.Quality -> when { lowered -> "Auto (lowered)"; quality == "auto" -> "Auto"; else -> quality }
    PlaybackPart.Picture -> fit
    PlaybackPart.Version -> version.orEmpty()
    PlaybackPart.Sleep -> when {
        sleep == -1 -> if (episode) "End of episode" else "End of film"
        sleepLeft != null -> SleepTimer.label(sleepLeft)
        sleep != null -> "$sleep min"
        else -> "Off"
    }
    PlaybackPart.Sound -> if (night) "Night mode" else "As mixed"
    PlaybackPart.Stream -> delivery.orEmpty()
    PlaybackPart.Report -> ""
}

/**
 * Speed, quality, picture, sleep timer, sound and what the stream is doing. The parts are listed
 * on the left with what each stands at, so the whole panel reads at a glance. The part in focus
 * shows its choices on the right. Nothing scrolls.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlaybackPanel(
    e: Engine, started: StartedPlayback?, modeNote: String?, dvNote: String?, onSpeed: (Float) -> Unit, onNight: () -> Unit, onReport: (() -> Unit)? = null,
    quality: String = "auto", lowered: Boolean = false, onQuality: ((String) -> Unit)? = null,
    sleep: Int? = null, sleepLeft: Long? = null, episode: Boolean = false, onSleep: (Int?) -> Unit = {},
    fit: PictureFit = PictureFit.Fit, onFit: (PictureFit) -> Unit = {}, live: Boolean = false, onLive: () -> Unit = {},
    versions: List<app.aurora.silo.Version> = emptyList(), fileId: String? = null, onVersion: (app.aurora.silo.Version) -> Unit = {},
    part: PlaybackPart = PlaybackPart.Speed, onPart: (PlaybackPart) -> Unit = {},
) {
    // The choice in use, in whichever part is open: focus starts there, and Right from the list lands there.
    val choice = remember { FocusRequester() }
    val rows = remember { PlaybackPart.entries.associateWith { FocusRequester() } }
    val scope = rememberCoroutineScope()
    val current = e.speed
    val plan = started?.plan
    val rungs = plan?.qualities.orEmpty()
    val parts = PlaybackPart.entries.filter {
        when (it) {
            PlaybackPart.Quality -> onQuality != null && rungs.isNotEmpty()
            PlaybackPart.Version -> versions.size > 1
            PlaybackPart.Report -> onReport != null
            else -> true
        }
    }
    val open = part.takeIf { it in parts } ?: PlaybackPart.Speed
    val gap = Arrangement.spacedBy(8.dp)
    Box(Modifier.fillMaxSize().background(Color(0xE6000000)), contentAlignment = Alignment.Center) {
        Row(Modifier.width(880.dp).height(430.dp)) {
            Column(Modifier.width(296.dp).focusProperties { right = choice }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                parts.forEach { p ->
                    val value = playbackValue(p, current, quality, lowered, fit.label, versions.firstOrNull { it.fileId == fileId }?.let { app.aurora.tv.ui.screens.versionLabel(it) },
                        sleep, sleepLeft, episode, e.nightMode, plan?.deliveryLabel)
                    PartRow(p.label, value, p == open, rows.getValue(p), onFocus = { onPart(p) }) { onPart(p); scope.launch { choice.focusSoon() } }
                }
            }
            Gap(w = 28.dp)
            // Left goes back to the open part's name. No other way leads out: Down from a choice never lands on another part.
            Column(Modifier.weight(1f).padding(top = 4.dp).focusProperties {
                onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Left) rows.getValue(open).requestFocus() else cancelFocusChange() }
            }.focusGroup()) {
                when (open) {
                    PlaybackPart.Speed -> {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                            // A speed off the list (2× while OK is held) still leaves focus somewhere: on its nearest neighbour.
                            val nearest = SpeedBook.speeds.minByOrNull { abs(it - current) }
                            SpeedBook.speeds.forEach { s ->
                                PillButton(if (s == 1f) "Normal" else "${fmtSpeed(s)}×", active = abs(s - current) < 0.01f, onClick = { onSpeed(s) },
                                    focusRequester = if (s == nearest) choice else null)
                            }
                        }
                        T(when {
                            e.speedLocked -> SPEED_LOCKED
                            episode -> "Kept for every episode of this series. While watching, hold OK for 2× until you let go."
                            else -> "While watching, hold OK for 2× until you let go."
                        }, Type.meta, color = if (e.speedLocked) G.fair else G.inkDim, modifier = Modifier.padding(top = 10.dp))
                    }
                    PlaybackPart.Quality -> {
                        val now = plan?.effectiveRecipe?.height?.let { "${it}p" }
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                            PillButton(when { lowered -> "Auto (lowered)"; quality == "auto" && now != null -> "Auto · $now"; else -> "Auto" },
                                active = quality == "auto", onClick = { onQuality?.invoke("auto") }, focusRequester = if (quality == "auto" || rungs.none { it.label == quality }) choice else null)
                            rungs.forEach { q -> PillButton(q.name, active = quality == q.label, onClick = { onQuality?.invoke(q.label) }, focusRequester = if (quality == q.label) choice else null) }
                        }
                        T(if (lowered) "Lowered after buffering. Auto restores the full quality." else "Auto picks the best your Fire TV and connection carry. A pick lasts for this film or episode.",
                            Type.meta, color = G.inkDim, modifier = Modifier.padding(top = 10.dp))
                    }
                    PlaybackPart.Picture -> {
                        Row(horizontalArrangement = gap) {
                            PictureFit.entries.forEach { f -> PillButton(f.label, active = f == fit, onClick = { onFit(f) }, focusRequester = if (f == fit) choice else null) }
                        }
                        T(fit.note, Type.meta, color = G.inkDim, modifier = Modifier.padding(top = 10.dp))
                    }
                    PlaybackPart.Version -> {
                        val at = versions.indexOfFirst { it.fileId == fileId }.coerceAtLeast(0)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                            versions.forEachIndexed { i, v ->
                                PillButton(app.aurora.tv.ui.screens.versionLabel(v), active = v.fileId == fileId, onClick = { if (v.fileId != fileId) onVersion(v) }, focusRequester = if (i == at) choice else null)
                            }
                        }
                        T("Another cut or file of this title. Playback carries on from the same minute.", Type.meta, color = G.inkDim, modifier = Modifier.padding(top = 10.dp))
                    }
                    PlaybackPart.Sleep -> {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                            PillButton("Off", active = sleep == null, onClick = { onSleep(null) }, focusRequester = if (sleep == null || (sleep != -1 && sleep !in SleepTimer.minutes)) choice else null)
                            SleepTimer.minutes.forEach { m -> PillButton("$m min", active = sleep == m, onClick = { onSleep(m) }, focusRequester = if (sleep == m) choice else null) }
                            PillButton(if (episode) "End of episode" else "End of film", active = sleep == -1, onClick = { onSleep(-1) }, focusRequester = if (sleep == -1) choice else null)
                        }
                        T(when {
                            sleep == -1 -> "Playback stops when this ${if (episode) "episode" else "film"} ends. Nothing plays after it."
                            sleepLeft != null -> "Playback stops in ${SleepTimer.label(sleepLeft)}. The picture dims for the last 45 seconds, and any button keeps it going."
                            else -> "Stops playback after a set time and keeps your place."
                        }, Type.meta, color = G.inkDim, modifier = Modifier.padding(top = 10.dp))
                    }
                    PlaybackPart.Sound -> {
                        OptionRow("Night mode: softer explosions, clearer speech", e.nightMode, choice, toggle = true, onClick = onNight)
                        T(nightModeHelp(e.speedLocked), Type.meta, color = G.inkDim, modifier = Modifier.padding(start = 12.dp, top = 6.dp))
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
                        facts.forEach { (k, v) ->
                            Row(Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp)) {
                                T(k, Type.meta, Modifier.width(140.dp), color = G.inkDim)
                                T(v, Type.meta, color = G.ink, maxLines = 4)
                            }
                        }
                        Gap(h = 8.dp)
                        OptionRow("Keep live stream figures in the corner while you watch", live, choice, toggle = true, onClick = onLive)
                    }
                    PlaybackPart.Report -> {
                        PillButton("Report a problem with this title", onClick = { onReport?.invoke() }, focusRequester = choice)
                        T("Sends your server owner what's wrong, the moment and how this Fire TV plays it.", Type.meta, color = G.inkDim, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { choice.focusSoon() }
}

/** A part of the Playback panel in the list on the left: its name, and what it stands at. */
@Composable
private fun PartRow(label: String, value: String, open: Boolean, fr: FocusRequester, onFocus: () -> Unit, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(10.dp), scale = 1f, ring = false, focusRequester = fr, onFocus = { if (it) onFocus() }) { f ->
        Row(Modifier.fillMaxWidth().background(when { f -> G.focus; open -> Color(0x29FFFFFF); else -> Color.Transparent }).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            T(label, Type.label, Modifier.weight(1f), color = if (f) Color.Black else if (open) G.ink else G.inkDim, maxLines = 1)
            if (value.isNotEmpty()) { Gap(w = 10.dp); T(value, Type.caption, color = if (f) Color(0xB3000000) else if (open) G.ink else G.muted, maxLines = 1) }
        }
    }
}

/** Silo's decision codes in plain words. */
/** The line under Night mode. On a bitstream the app leaves the sound alone, and says where to look instead. */
internal fun nightModeHelp(bitstream: Boolean): String =
    if (bitstream) "Not for this sound: it goes to your receiver as a surround bitstream, and the app leaves it untouched. Many receivers have their own night setting, often called Dynamic range or Late night."
    else "Works on sound the Fire TV decodes. A surround bitstream to your receiver is left untouched."

internal fun reasonText(code: String): String = when {
    // The Cube's Stream panel showed "Client dv8 base layer": the server's own code, unread.
    code.contains("dv8", true) -> "Your Fire TV plays this file as it is. Its Dolby Vision shows as plain HDR, the layer underneath."
    code.contains("surround", true) -> "The sound is converted to Dolby Digital 5.1, so your sound system gets surround."
    code.contains("direct", true) || code.contains("original", true) -> "Your Fire TV plays this file as it is."
    code.contains("container", true) -> "The file's container needs repackaging; picture and sound stay untouched."
    code.contains("audio", true) -> "The sound format needs converting for this Fire TV."
    code.contains("video", true) || code.contains("codec", true) -> "The picture format needs converting for this Fire TV."
    code.contains("bitrate", true) || code.contains("quality", true) -> "Your quality setting caps the bitrate."
    code.contains("subtitle", true) -> "The chosen subtitle is drawn into the picture."
    else -> code.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** Shown after a while paused: what's on and who's in it. */
@Composable
private fun PausedInfo(w: Item) {
    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xE6000000), Color(0x80000000), Color.Transparent)))) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = G.safeX + 24.dp).width(560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("You're watching", Type.meta, color = G.inkDim)
            T(if (w.isEpisode) w.seriesTitle ?: w.title else w.title, Type.headline, maxLines = 2)
            if (w.isEpisode) T(listOfNotNull(w.episodeLabel, w.title).joinToString("  "), Type.title, maxLines = 1)
            // A film's plot stays back while it is being watched, when the profile keeps plots hidden.
            val hide = LocalGraph.current.settings.hideFilmPlots && !w.isEpisode && !w.played
            (if (hide) w.tagline else w.overview)?.takeIf { it.isNotBlank() }?.let { T(it, Type.body, maxLines = 4, color = G.ink) }
            if (w.cast.isNotEmpty()) T("Starring " + w.cast.take(4).joinToString(", ") { it.name }, Type.meta, color = G.inkDim, maxLines = 2)
            T("Paused", Type.meta, color = G.inkDim)
        }
    }
}

@Composable
private fun EpisodesStrip(w: Item, onPick: (String) -> Unit) {
    val graph = LocalGraph.current
    val seriesId = w.seriesId ?: return
    // Every season, not only this one: the chips switch without leaving the player.
    val seasons = app.aurora.tv.ui.components.rememberLoader(seriesId to "player-seasons") {
        graph.catalog.seasons(seriesId).sortedBy { if (it.isSpecials) 9999 else it.number }
    }
    var season by remember(w.id) { mutableStateOf(w.seasonNumber) }
    val eps = app.aurora.tv.ui.components.rememberLoader(seriesId to season) { season?.let { graph.catalog.episodes(seriesId, it) } ?: emptyList() }
    val fr = remember { FocusRequester() }
    var placed by remember { mutableStateOf(false) }
    val spoilerSafe = graph.settings.spoilerSafe || graph.features.hideEpisodeImages || graph.features.hideEpisodeText
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color(0x66000000), 1f to Color(0xF2000000)))) {
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom + 8.dp)) {
            val list = (seasons.load as? app.aurora.tv.ui.components.Load.Ready)?.value.orEmpty()
            if (list.size > 1) LazyRow(Modifier.focusRestorer(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = G.safeX), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list.size) { i ->
                    val s = list[i]
                    app.aurora.tv.ui.screens.Chip(s.title.ifBlank { if (s.isSpecials) "Specials" else "Season ${s.number}" }, s.number == season) { season = s.number }
                }
            } else T("Season ${w.seasonNumber ?: ""}", Type.title, Modifier.padding(start = G.safeX))
            Gap(h = 10.dp)
            when (val l = eps.load) {
                app.aurora.tv.ui.components.Load.Loading -> Box(Modifier.height(190.dp).padding(start = G.safeX)) { Spinner(28.dp) }
                is app.aurora.tv.ui.components.Load.Failed -> Row(Modifier.height(190.dp).padding(start = G.safeX), verticalAlignment = Alignment.CenterVertically) {
                    T("Couldn't load the episodes.", Type.body); Gap(w = 16.dp)
                    PillButton("Try again", onClick = eps::retry, focusRequester = fr)
                    LaunchedEffect(Unit) { fr.focusSoon() }
                }
                is app.aurora.tv.ui.components.Load.Ready -> {
                    val episodes = l.value
                    val current = episodes.indexOfFirst { it.id == w.id }.let { if (it < 0) 0 else it }
                    val state = rememberLazyListState(current)
                    LazyRow(Modifier.focusRestorer(fr), state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = G.safeX, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                        itemsIndexed(episodes, key = { _, it -> it.id }) { i, ep ->
                            val hide = spoilerSafe && w.seasonNumber == season && i > current && !ep.played
                            Column(Modifier.width(200.dp)) {
                                Focusable({ if (ep.id != w.id) onPick(ep.id) }, Modifier.size(200.dp, 112.dp), focusRequester = if (i == current) fr else null,
                                    label = "Episode ${ep.episodeNumber ?: ""}, ${ep.title}" + if (ep.id == w.id) ", now playing" else "") {
                                    Art(ep.stillUrl ?: ep.backdropUrl, Modifier.fillMaxSize(), obscure = hide)
                                    if (ep.id == w.id) Box(Modifier.align(Alignment.TopStart).padding(6.dp).background(G.accent, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                        T("Now playing", Type.caption, color = G.onAccent)
                                    }
                                    ep.progress?.let { app.aurora.tv.ui.components.ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp)) }
                                }
                                Gap(h = 6.dp)
                                T("${ep.episodeNumber ?: ""}. ${ep.title}", Type.label, maxLines = 1)
                                if (!hide) T(ep.overview.orEmpty(), Type.caption, maxLines = 2)
                            }
                        }
                    }
                    // Focus goes to the playing episode once; switching season leaves it on the chips.
                    if (!placed) LaunchedEffect(Unit) { delay(16); fr.focusSoon(); placed = true }
                }
            }
        }
    }
}

/**
 * The places to jump to, along the foot of the picture. The film plays on above it. The strip starts
 * on the part playing now, with one before it in sight, and "Now" moves on as the film does.
 */
@Composable
private fun ChaptersStrip(stops: Stops, pos: () -> Double, w: Item, tiles: TilePictures?, onPick: (app.aurora.silo.Chapter) -> Unit) {
    val graph = LocalGraph.current
    val fr = remember { FocusRequester() }
    val list = stops.list
    val now by remember(stops) { derivedStateOf { list.indexOfLast { it.start <= pos() }.coerceAtLeast(0) } }
    val opened = remember { now }
    val state = rememberLazyListState((opened - 1).coerceAtLeast(0))
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color(0xA6000000), 1f to Color(0xF2000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom)) {
            T(if (stops.even) "Jump to" else "Chapters", Type.label, Modifier.padding(start = G.safeX, bottom = 2.dp), color = G.ink, shadow = true)
            LazyRow(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = G.safeX, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                itemsIndexed(list, key = { _, c -> c.index }) { i, c ->
                    val name = c.title.ifBlank { if (stops.even) clock(c.start) else "Chapter ${i + 1}" }
                    Column(Modifier.width(160.dp)) {
                        Focusable({ onPick(c) }, Modifier.size(160.dp, 90.dp), focusRequester = if (i == opened) fr else null, label = if (i == now) "$name, playing now" else name) {
                            StopPicture(c, w, tiles)
                            if (i == now) Box(Modifier.align(Alignment.TopStart).padding(6.dp).background(G.accent, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                T("Now", Type.caption, color = G.onAccent)
                            }
                        }
                        Gap(h = 5.dp)
                        T(name, Type.label, maxLines = 1)
                        if (!stops.even) T(clock(c.start), Type.caption)
                    }
                }
            }
            LaunchedEffect(Unit) { delay(16); fr.focusSoon() }
        }
    }
}

/** A chapter's own picture from the server, else the film's picture at that second, else the title's. */
@Composable
private fun StopPicture(c: app.aurora.silo.Chapter, w: Item, tiles: TilePictures?) {
    val graph = LocalGraph.current
    val own = graph.catalog.imageUrl(c.thumbnailUrl)
    // A few seconds in: the first frame of a part is often black.
    val tile by androidx.compose.runtime.produceState<ImageBitmap?>(null, tiles, c.start, own) {
        value = if (own == null) try { tiles?.at(c.start + 5) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } else null
    }
    val t = tile
    if (t != null) androidx.compose.foundation.Image(t, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
    else Art(own ?: w.stillUrl ?: w.backdropUrl ?: w.seriesBackdropUrl, Modifier.fillMaxSize())
}

/**
 * Subtitles from the server's providers, such as OpenSubtitles: pick a
 * language, then a release. Silo stores the file and playback picks it up.
 */
/** "0.5 s later", "1.2 s earlier" or "Original timing", for a stored offset. */
internal fun timingText(offsetMs: Int): String = when {
    offsetMs == 0 -> "Original timing"
    else -> String.format(java.util.Locale.UK, "%.1f s %s", kotlin.math.abs(offsetMs) / 1000.0, if (offsetMs > 0) "later" else "earlier")
}

/** What a finished sync job means, in words. Null while it runs. */
internal fun syncOutcome(job: app.aurora.silo.SubtitleSyncJob?): String? = when (job?.status) {
    "synced" -> "Matched to the audio."
    "already_synced" -> "Already in step with the audio."
    "no_match" -> "Couldn't match these to the audio. Use earlier or later instead."
    "failed" -> if (job.failure == "no_audio") "This file has no audio Silo can listen to." else "Silo couldn't check this subtitle."
    else -> null
}

/**
 * Subtitle timing: Silo listens to the audio and lines the subtitle up, or the viewer moves it in
 * tenths of a second. The move is a draft until Apply, so the stream reopens once and not at every
 * press. Silo stores the fix for everyone who plays this file.
 */
@Composable
private fun SubtitleTimingPanel(fileId: String, key: String, track: SubtitleTrack?, onChanged: () -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    var state by remember { mutableStateOf<app.aurora.silo.SubtitleSyncState?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** The delay being tried. Null until a step is pressed: then it starts from what Silo holds. */
    var draft by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(key) { state = runCatching { graph.catalog.subtitleSync(fileId, key) }.onFailure { note = friendly(it) }.getOrNull() }
    fun save(to: Int) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val etag = state?.etag ?: runCatching { graph.catalog.subtitleSync(fileId, key).etag }.getOrNull()
                state = graph.catalog.setSubtitleTiming(fileId, key, to, state?.timing?.scale ?: 1.0, etag)
                draft = null
                Toast.show("Subtitles: ${timingText(to).lowercase()}")
                onChanged()
            } catch (c: CancellationException) { throw c } catch (e: Exception) {
                note = if (e is app.aurora.silo.SiloException && e.status == 412) "Someone changed this subtitle meanwhile. Try again." else friendly(e)
                state = runCatching { graph.catalog.subtitleSync(fileId, key) }.getOrNull()
            }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000))) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 120.dp).width(620.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val saved = state?.timing?.offsetMs ?: 0
            val d = draft ?: saved
            T("Subtitle timing", Type.title)
            Gap(h = 4.dp)
            T(track?.let { subtitleName(it) } ?: if (state == null && note == null) "Loading…" else "This subtitle", Type.meta)
            Gap(h = 8.dp)
            T(SubtitleDelay.text(d), Type.headline)
            T(if (d != saved) "Not saved yet. Silo holds ${SubtitleDelay.text(saved).lowercase()}." else "Words before the speech? Move them later. Words after it? Move them earlier.", Type.meta, color = G.inkDim)
            Gap(h = 10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleDelay.steps.forEach { by -> PillButton(SubtitleDelay.stepLabel(by), onClick = { draft = SubtitleDelay.step(d, by) }) }
            }
            Gap(h = 10.dp)
            SubtitleDelay.apply(saved, d)?.let { label -> OptionRow(if (busy) "Saving…" else label, false) { save(d) } }
            OptionRow(if (busy && draft == null) "Listening to the audio…" else "Match to the audio", false, fr) {
                if (busy) return@OptionRow
                busy = true; note = null
                scope.launch {
                    try {
                        var s = graph.catalog.startSubtitleSync(fileId, key)
                        var polls = 0
                        while (s.sync?.active == true && polls < 90) { delay(2_000); polls++; s = graph.catalog.subtitleSync(fileId, key) }
                        state = s
                        draft = null
                        note = syncOutcome(s.sync) ?: "Still working. Silo keeps going: check again in a minute."
                        if (s.sync?.status == "synced") { Toast.show("Subtitles matched to the audio"); onChanged() }
                    } catch (c: CancellationException) { throw c } catch (e: Exception) { note = friendly(e) }
                    busy = false
                }
            }
            if (saved != 0 || d != 0) OptionRow("Back to original timing", false) { if (saved == 0) draft = 0 else save(0) }
            note?.let { Gap(h = 8.dp); T(it, Type.body, color = G.inkDim) }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
private fun FindSubtitlesPanel(fileId: String, w: Item, onDone: (String) -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    val device = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language?.ifBlank { null } ?: "en"
    val languages = SubtitleLanguages.first(device, w.originalLanguage)
    val rest = remember(languages) { SubtitleLanguages.rest(languages) { langName(it) } }
    /** The long list, opened from "More languages". */
    var all by remember { mutableStateOf(false) }
    var lang by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<app.aurora.silo.SubtitleSearch?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lang) {
        val l = lang ?: return@LaunchedEffect
        results = null; error = null
        try { results = graph.catalog.searchSubtitles(fileId, listOf(l)) } catch (c: CancellationException) { throw c } catch (e: Exception) { error = friendly(e) }
    }
    // Back from the releases steps back to the languages, not out of the whole search.
    androidx.activity.compose.BackHandler(enabled = (lang != null || all) && !busy) { if (lang != null) lang = null else all = false }
    val other = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000))) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 120.dp).width(720.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T("Find subtitles online", Type.title)
            Gap(h = 4.dp)
            T(if (lang == null) "Choose a language." else "Choose a release. The closest match to your file is first.", Type.meta)
            Gap(h = 10.dp)
            if (lang == null && all) {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 330.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(rest.size) { i -> val l = rest[i]; OptionRow(langName(l) ?: l, false, if (i == 0) fr else null) { lang = l } }
                }
                LaunchedEffect(Unit) { fr.focusSoon() }
            } else if (lang == null) {
                languages.forEachIndexed { i, l -> OptionRow(langName(l) ?: l, false, if (i == 0) fr else null) { lang = l } }
                OptionRow("More languages", false) { all = true }
                LaunchedEffect(Unit) { fr.focusSoon() }
            } else {
                val r = results
                when {
                    error != null -> T(error!!, Type.body)
                    r == null -> Spinner(28.dp)
                    r.results.isEmpty() -> T("No ${langName(lang) ?: lang} subtitles found for this file.", Type.body)
                    else -> {
                        val found = remember(r) { r.results.sortedByDescending { it.score }.take(30) }
                        androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { items(found.size) { i -> val res = found[i]
                            val label = listOfNotNull(res.releaseName.ifBlank { null } ?: langName(res.language), res.provider.replaceFirstChar(Char::uppercase),
                                if (res.hearingImpaired) "SDH" else null, if (res.downloads > 0) "${res.downloads} downloads" else null).joinToString("  ·  ")
                            OptionRow(label, false, if (i == 0) fr else null) {
                                if (busy) return@OptionRow
                                busy = true
                                scope.launch {
                                    try { graph.catalog.downloadSubtitle(fileId, res); onDone(res.language) } catch (c: CancellationException) { throw c } catch (e: Exception) { error = friendly(e) }
                                    busy = false
                                }
                            }
                        } }
                        LaunchedEffect(r) { fr.focusSoon() }
                    }
                }
                r?.warnings?.firstOrNull()?.let { Gap(h = 8.dp); T(it, Type.caption) }
                // Always something to press, even after an error or an empty search.
                if (error != null || r != null) {
                    Gap(h = 8.dp)
                    OptionRow("Choose another language", false, other) { lang = null }
                    if (error != null || r?.results.isNullOrEmpty()) LaunchedEffect(error, r) { other.focusSoon() }
                }
            }
        }
        if (busy) Box(Modifier.align(Alignment.Center)) { Spinner(40.dp) }
    }
}

/** Under the subtitle list when the server has no subtitle search switched on. */
const val MORE_SUBS_OFF = "Only the subtitles in the file are here. Your server has no subtitle search switched on: its admin can turn on OpenSubtitles, and then Find subtitles online shows here."

/** The note after Silo found another way to play a file this Fire TV couldn't. */
fun recoveredText(delivery: String): String = when (delivery) {
    "Transcode" -> "That file didn't play on this Fire TV, so your server is converting it."
    "Direct stream" -> "That file didn't play on this Fire TV, so your server is repackaging it."
    else -> "That didn't play, so your server found another copy."
}

/** The speed Auto plans from: the latest test, held under the profile's maximum bitrate. */
internal fun cappedKbps(measured: Int?, cap: Int?): Int? = when {
    cap == null -> measured
    measured == null -> cap
    else -> minOf(measured, cap)
}
