package app.aurora.tv.ui.player

import kotlinx.datetime.toKotlinLocalTime

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import app.aurora.tv.ui.components.focusSoon
import android.view.KeyEvent as AKey
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.aurora.silo.versionToPlay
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
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SpeedBook
import app.aurora.silo.lounge.AutoSkip
import app.aurora.silo.lounge.LiveStats
import app.aurora.silo.lounge.NextUp
import app.aurora.silo.lounge.PictureFit
import app.aurora.silo.lounge.PreviousKey
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.silo.lounge.SubtitleLanguages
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
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ReportProblemPanel
import app.aurora.silo.QualityChange
import app.aurora.silo.StallWatch
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.TitleArt
import app.aurora.tv.ui.components.fadeEdges
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import app.aurora.silo.ReportOutcome
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.abs

private const val HIDE_AFTER_MS = 5_000L
/** The name and the time line a film opens with stay this long over its first pictures. */
private const val QUIET_MS = 4_000L
/** How long the curtain takes to become the film. */
internal const val CURTAIN_MS = 500
/** The chapter strip over a playing film goes after this long without a key. */
private const val STRIP_HIDE_MS = 15_000L
/** Why the speed won't move, in the panel and as a short note. */
internal const val SPEED_LOCKED = "Speed stays at 1× for this sound. Your Fire TV is passing surround sound to your receiver untouched, and sound in that form can’t be sped up. Choose a stereo audio track to change speed."
internal const val SOUND_LOCKED = "Your receiver decodes this sound, so the app leaves it as it is. Pick a stereo track to change it."
/** What the page says when the server closed the stream on purpose. */
internal const val STREAM_ENDED = "Your server ended this stream. It was paused too long, or its owner stopped it."
internal const val SPEED_LOCKED_SHORT = "Speed stays at 1×: surround sound is going to your receiver untouched. Choose a stereo audio track to change speed."
/** "Still watching?" needs this many episodes in a row as well as the profile's quiet time. */

internal enum class Panel { None, Audio, Speed, Episodes, Chapters, FindSubs, SubTiming, Report, More }

private sealed interface Phase {
    data object Loading : Phase
    data object Playing : Phase
    /** [away]: the server did not answer at all, so another file of the title would not come either. [signIn]: only a new sign-in mends it. */
    data class Failed(val message: String, val away: Boolean = false, val signIn: Boolean = false) : Phase
    /** The episode is over and nobody could say what follows it. */
    data object NextMissing : Phase
    /** The film stands still and the player has no try left. The stream stays open behind the choice: if it moves, the choice goes. */
    data class Stalled(val message: String, val playerStuck: Boolean = false) : Phase
    data object StillWatching : Phase
    /** The line is too slow for the best file: the viewer says once which one plays. */
    data class Thin(val between: ThinLine, val answer: kotlinx.coroutines.CompletableDeferred<String>) : Phase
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

    var controls by remember { mutableStateOf(false) }
    /** The few seconds a film opens with: its name and its time line stand over the picture, and nothing takes focus. */
    var quiet by remember { mutableStateOf(false) }
    /** The curtain has gone, so the name may stand over the film. */
    var named by remember { mutableStateOf(false) }
    /** The engine whose first picture has reached the screen. Until it is the engine in use, the curtain hangs. */
    var shownOn by remember { mutableStateOf<Engine?>(null) }
    // The engine whose curtain has gone, fade and all: a Skip button waits for it, so it never stands on the curtain.
    var liftedOn by remember { mutableStateOf<Engine?>(null) }
    /** What is known of the title before its stream is: the picture for the curtain. */
    var early by remember { mutableStateOf(knownNow(graph, nav, initial.contentId)) }
    // Which film [early] was read for. Between a press on another film and that reading, it still holds the one before.
    var earlyFor by remember { mutableStateOf(initial.contentId) }
    /** The page Play was pressed on, read before that page goes: the opening starts from its picture and its lettering. */
    val from = remember { OpenedFrom.now(nav, early) }
    /** The name's way: it stands where the page had it, goes to the middle, and once the film is there to the bar. */
    var onPage by remember { mutableStateOf(from.name != null) }
    LaunchedEffect(Unit) { delay(app.aurora.tv.ui.theme.Motion.ms(NAME_STAY_MS).toLong()); onPage = false }
    val stage = remember { NameStage() }
    /** The line on what Down brings, for the first few films only. */
    val hint = remember { MoreHint.due(context) }
    /** When the server was asked for the stream now opening, and how long ago that is. */
    var waited by remember { mutableLongStateOf(0L) }
    /** Ends the wait for an opening the viewer has given up on. */
    var letGo by remember { mutableStateOf(kotlinx.coroutines.CompletableDeferred<Unit>()) }
    /** The look for the next episode failed. It is tried again quietly, and said at the end. */
    var nextLost by remember { mutableStateOf(false) }
    var nextTries by remember { mutableIntStateOf(0) }
    var looking by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(Panel.None) }
    // The part of the Playback panel last looked at: the panel comes back on it.
    // The Playback sheet opens on the part used last, tonight or last week. The Sleep timer button opens it on the times themselves.
    var playbackPart by remember { mutableStateOf(PlaybackPart.entries.firstOrNull { it.name == settings.playbackPart } ?: PlaybackPart.Speed) }
    var sleepOnly by remember { mutableStateOf(false) }
    LaunchedEffect(panel) { if (panel != Panel.Speed) sleepOnly = false }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubSec by remember { mutableStateOf<Double?>(null) }
    var postPlayDismissed by remember { mutableStateOf(false) }
    /** The film is over and what follows waits for a press: the last frame stands with the card on it. */
    var lastFrame by remember { mutableStateOf(false) }
    var cardHeld by remember { mutableStateOf(false) }
    /** The viewer chose the credits, so nothing starts by itself after them. */
    var noCount by remember { mutableStateOf(false) }
    /** The value list open in the "How subtitles look" column of the sound and subtitle sheet. Back closes it first. */
    var lookList by remember { mutableStateOf<String?>(null) }
    /** The look of the subtitles is being chosen while none are on: a sample line stands on the film. */
    var lookSample by remember { mutableStateOf(false) }
    /** The range Silo's setting skipped a moment ago, while its Undo pill shows. */
    var skipUndo by remember { mutableStateOf<MarkerSegment?>(null) }
    /** Where a long jump left from, for the few seconds the way back is offered. A row of jumps keeps the first place. */
    var jumpedFrom by remember(req.contentId) { mutableStateOf<Double?>(null) }
    /** The jump came from the strip of chapters: Up opens that strip again, so the way back waits with the controls. */
    var jumpedInStrip by remember { mutableStateOf(false) }
    var jumpedAt by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    /** The focus is on a button which waits over the film. */
    var waitHeld by remember { mutableStateOf(false) }
    var fit by remember { mutableStateOf(PictureFit.of(settings.pictureFit)) }
    var liveStats by remember { mutableStateOf(settings.liveStats) }
    var autoplays by remember { mutableIntStateOf(0) }
    val skipped = remember { mutableStateMapOf<String, Boolean>() }
    var subStyle by remember { mutableStateOf<app.aurora.silo.SubtitleStyle?>(null) }
    val styles = remember { StyleKeeper(graph.scope, save = { graph.catalog.saveSubtitleStyle(it) }, show = { subStyle = it; engine?.applySubtitleStyle(it) }, failed = { Toast.show(StyleKeeper.LOST) }) }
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
    /** What Silo's timing of this subtitle was when the film got it. What is tried since then is a shift on top. */
    var timingBase by remember(engine, subtitle?.trackId) { mutableStateOf<Int?>(null) }
    /** A subtitle found online is on its way from its provider. */
    var fetching by remember { mutableStateOf(false) }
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
    /** Where a jump through the server is heading while the stream opens again. More presses move it. */
    var seekingTo by remember(req.contentId) { mutableStateOf<Double?>(null) }
    /** The size of the jump button last pressed: OK pressed again while the stream opens repeats it. */
    var lastJump by remember { mutableStateOf<Double?>(null) }
    /** The control a jump through the server was pressed on. Focus returns to it when the film is back. */
    var refocus by remember { mutableStateOf<FocusRequester?>(null) }
    val skipFocus = remember { FocusRequester() }
    val offerFocus = remember { FocusRequester() }
    /** The chapters, or a sheet, were opened from the bare picture and close to that. */
    var overPicture by remember { mutableStateOf(false) }
    val skipUndoFocus = remember { FocusRequester() }
    val jumpFocus = remember { FocusRequester() }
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
                // The page every other failure has. Try again opens the film here, where it stood.
                engine?.pause()
                phase = Phase.Failed(STREAM_ENDED, away = true)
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
        e.throughputKbps?.let { graph.sawLine(it) }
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

    fun ownFile(st: StartedPlayback) = st.plan.delivery == app.aurora.silo.lounge.SoundPick.ORIGINAL
    /** A film watched incognito leaves nothing on this Fire TV, its index included. */
    fun indexKey(st: StartedPlayback): String? = if (ownFile(st) && !req.leavesNoTrace) app.aurora.silo.lounge.CueTrim.key(graph.store.server, st.playing) else null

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
            embedded = embedded, avoidDolbyVision = dvNote != null, needKbps = st.plan.deliveredKbps, seekable = hls || st.plan.timeline.canSeekAnywhere, offsetMs = (st.plan.timeline.offsetSeconds * 1000).toLong(), initialAudio = soundFor(st), audioCount = soundTracks(st), ownSound = settings.ownSound, ownFile = ownFile(st), indexKey = indexKey(st)).also { if (paused) it.pause(); if (speed != 1f) it.changeSpeed(speed) }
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
        if (ownFailed) { ownSoundBroken = true; Trace.say("sound: the app’s own decoder failed, the next plan goes without it") }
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
        if (cantLowerShown != id) { cantLowerShown = id; Toast.show("Can’t lower quality for this video") }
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
        changeQuality({ s, p -> s.restore(p) }) { r -> if (r == QualityChange.Failed) Toast.show("Couldn’t reach Silo. Try again.") }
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

    /** Finds what follows [w]: Silo's pick in a shuffle, else the next episode. A failed look is remembered and tried again. */
    suspend fun lookForNext(w: Item): NextLook {
        val sid = req.shuffleId
        val found = if (sid == null) NextLook.after(graph.catalog, w) else try {
            // A shuffle plays Silo's pick next, never the following episode.
            val sh = shuffle?.takeIf { it.id == sid && it.current.id == w.id } ?: graph.catalog.shuffle(sid)
            shuffle = sh
            sh.next.takeIf { it.id != w.id }?.let { NextLook.Found(it) } ?: NextLook.None
        } catch (c: CancellationException) { throw c } catch (e: Exception) { NextLook.Failed }
        if (watch?.id != w.id) return found
        if (found is NextLook.Found) next = found.item
        nextLost = found == NextLook.Failed
        if (nextLost) { nextTries++; Trace.say("next: the look for what follows failed, try $nextTries") }
        return found
    }

    // ---------------------------------------------------------------- start or restart
    LaunchedEffect(req, reopen) {
        finishSession()
        phase = Phase.Loading
        postPlayDismissed = false; lastFrame = false; noCount = false
        skipUndo = null
        nextLost = false; nextTries = 0
        skipped.clear()
        // The curtain needs a picture now. The next episode is already known by name; anything else is read below, before the stream is asked for.
        val here = req.contentId
        early = next?.takeIf { it.id == here } ?: early?.takeIf { it.id == here } ?: knownNow(graph, nav, here, opened = here == initial.contentId)
        earlyFor = here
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
                // Resume a few seconds early, as the profile asks.
                val wantAudio = carryAudio?.takeIf { req.audioTrackIndex == null }
                val preAt = System.currentTimeMillis()
                // Read here and handed on, so the curtain has its picture and its name while the server gets the stream ready.
                val pre = try { graph.catalog.watch(req.contentId) } catch (c: CancellationException) { throw c } catch (e: Exception) { null }
                if (pre != null) early = pre
                if (pre != null) Trace.say("opening: title details in ${System.currentTimeMillis() - preAt} ms")
                // The best file needs more than the line brings, and a lighter one stands beside it. Asked once, on a film the
                // viewer has started: an episode which follows by itself has nobody to ask, and takes the lighter one.
                val thin = pre?.takeIf { req.fileId == null }?.let { i -> ThinLine.of(i, graph.device, asProfile.qualityPreference, settings.versionDefault, graph.lineKbps()) }
                if (thin != null && settings.thinLine == app.aurora.silo.lounge.VersionPick.ASK && !graph.kids && channelId == null && here == initial.contentId && !resumePaused) {
                    val answer = kotlinx.coroutines.CompletableDeferred<String>()
                    Trace.say("version: asking, the line brings ${thin.lineKbps} kbps and the best file needs ${thin.bestKbps}")
                    phase = Phase.Thin(thin, answer)
                    settings.thinLine = answer.await()
                    phase = Phase.Loading
                }
                val line = if (thin != null && settings.thinLine != app.aurora.silo.lounge.VersionPick.ANYWAY) thin.lineKbps else null
                if (thin != null) Trace.say("version: the line brings ${thin.lineKbps} kbps, the best file needs ${thin.bestKbps}: ${if (line != null) "a lighter one plays" else "it plays anyway"}")
                var s = PlaybackSession(graph.catalog, graph.playback, deviceNow(), asProfile, settings.versionDefault, line) { cappedKbps(graph.recentKbps(), feat.maxBitrateKbps) }
                val resumeAt = pre?.takeIf { req.startAt == null && settings.resumeRewind > 0 && it.resumeSeconds > settings.resumeRewind }?.let { it.resumeSeconds - settings.resumeRewind }
                val carriedAudio = wantAudio?.let { a -> pre?.versionToPlay(req.fileId, graph.device, asProfile.qualityPreference, settings.versionDefault, line)?.audioTracks?.let { list -> matchAudio(list, a) } }
                val ask = if (carriedAudio != null) req.copy(audioTrackIndex = carriedAudio) else req
                val first = if (resumeAt != null) ask.copy(startAt = resumeAt) else ask
                // One stream from this app at a time: this opening waits for the one before it and for the stream being closed.
                // Let the start finish even if the viewer backs out, so the session it opens is stopped, not left open.
                val asked = System.currentTimeMillis()
                val free = letGo
                suspend fun open(with: PlaybackSession) = graph.streams.open {
                    with.say = Trace::say
                    // Time spent before this line went to the title's details and to the stream before this one closing.
                    Trace.say("opening: ${System.currentTimeMillis() - asked} ms waiting for the stream before")
                    val asking = graph.scope.async { runCatching { with.start(first, pre) } }
                    try {
                        // A viewer who gives up on a long wait frees the way at once. What the server still opens is closed when it comes.
                        withContext(NonCancellable) {
                            kotlinx.coroutines.selects.select<Result<StartedPlayback>> {
                                asking.onAwait { it }
                                free.onAwait { Result.failure(CancellationException("the viewer gave up on this opening")) }
                            }
                        }.getOrThrow()
                    } finally {
                        if (!asking.isCompleted) graph.streams.close { asking.await(); if (with.isStarted) with.stop(with.started.playerStartSeconds, true) }
                        else if (!currentCoroutineContext().isActive && with.isStarted) graph.streams.close { with.stop(with.started.playerStartSeconds, true) }
                    }
                }
                val st = try { open(s) } catch (e: PlaybackUnavailable) {
                    // Silo says the same ask could pass in a moment: a stream just closed still in its count, or a busy
                    // moment at the start. One quiet second try, then the viewer is told.
                    if (!e.retryable) throw e
                    Trace.say("start refused (${e.reason}), one more try in ${StartRefusal.WAIT_MS} ms")
                    delay(StartRefusal.WAIT_MS)
                    s = PlaybackSession(graph.catalog, graph.playback, deviceNow(), asProfile, settings.versionDefault, line) { cappedKbps(graph.recentKbps(), feat.maxBitrateKbps) }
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
                    embedded = embedded, avoidDolbyVision = dvNote != null, needKbps = st.plan.deliveredKbps, seekable = hls || st.plan.timeline.canSeekAnywhere, offsetMs = (st.plan.timeline.offsetSeconds * 1000).toLong(), initialAudio = soundFor(st), audioCount = soundTracks(st), ownSound = settings.ownSound, ownFile = ownFile(st), indexKey = indexKey(st))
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
                    if (swapSaid != st.watch.id) { swapSaid = st.watch.id; Toast.show(if (st.pickRefused != null) "Your server would not play the picked file here. Playback, then Stream, says why." else "Your server chose another file than the one ticked. Playback, then Stream, says which.") }
                }
                if (ask.fileId == null && settings.versionDefault != app.aurora.silo.lounge.VersionPick.BEST) Trace.say("version: this Fire TV’s default is \"${app.aurora.silo.lounge.VersionPick.label(settings.versionDefault)}\"")
                st.plan.selectedTracks?.audio?.index?.let { i -> st.playing.audioTracks.getOrNull(i)?.let { a -> Trace.say("sound: the plan names track ${i + 1} of ${st.playing.audioTracks.size} (${a.codec} ${a.channels} ch)") } }
                if (resumePaused) { engine?.pause(); resumePaused = false }
            }
            subStyle?.let { engine?.applySubtitleStyle(it) }
            phase = Phase.Playing
            if (seekingTo == req.startAt) seekingTo = null
            // A film opens on its picture. The bar comes up by itself only where somebody was using it, or where the film waits for Play.
            controls = panel == Panel.None && (refocus != null || engine?.wantsPlay == false)
            quiet = !controls && panel == Panel.None && req.channelId == null
            touch()
            channelNote = req.channelId != null
            val w = watch!!
            okDown = false; okHeld = false; heldFrom = null
            // A speed chosen for this series holds for every episode of it. A bitstream snaps back to 1 by itself.
            SpeedBook.get(settings.seriesSpeeds, w.seriesId)?.let { engine?.changeSpeed(it) }
            if (incognito) Toast.show("Incognito: nothing about this goes into your history")
            val sid = req.shuffleId
            // A channel's next film comes from its schedule when this one ends.
            next = null
            if (req.channelId == null) lookForNext(w)
            trick = started?.playing?.takeIf { it.trickplayAvailable }?.let { v -> runCatching { graph.catalog.trickplay(w.id, v.fileId) }.getOrNull() }
        } catch (c: CancellationException) { throw c } catch (e: Exception) {
            // The account's limit of videos at once: say what is playing, so the household knows which one to stop.
            Trace.say("error: the start failed before a stream opened: ${e.javaClass.simpleName}" + ((e as? app.aurora.silo.SiloException)?.let { " http ${it.status}" } ?: ""))
            phase = Phase.Failed(if (e is PlaybackUnavailable && e.reason == StartRefusal.LIMIT) StartRefusal.atLimit(e.message, graph.catalog.activeStreams()) else friendly(e),
                signIn = (e as? app.aurora.silo.SiloException)?.isAuth == true,
                away = (e as? app.aurora.silo.SiloException)?.isOffline == true || (e is java.io.IOException && e !is app.aurora.silo.SiloException))
        }
    }

    // How long the server has been asked for this stream: the curtain says so, and later offers a way out.
    LaunchedEffect(req, reopen, phase == Phase.Loading) {
        waited = 0
        val from = android.os.SystemClock.elapsedRealtime()
        while (phase == Phase.Loading) { delay(500); waited = android.os.SystemClock.elapsedRealtime() - from }
    }
    // A look for the next episode which failed is made again, quietly, for as long as the episode runs.
    LaunchedEffect(nextLost, nextTries, watch?.id) {
        val w = watch ?: return@LaunchedEffect
        if (!nextLost || req.channelId != null || phase == Phase.NextMissing) return@LaunchedEffect
        delay(NextLook.waitBefore(nextTries - 1))
        lookForNext(w)
    }
    // The curtain goes when this engine's own first picture is there, or when the film moves on without saying so.
    LaunchedEffect(engine) {
        val e = engine ?: return@LaunchedEffect
        val from = e.positionMs
        snapshotFlow { e.begun || (e.playing && e.positionMs > from + 1_500) }.first { it }
        shownOn = e
    }
    // The curtain says the name while it hangs. Once it has gone, the name and the line come, stay a moment and go.
    LaunchedEffect(shownOn) { shownOn?.let { delay(CURTAIN_MS.toLong()); liftedOn = it } }
    LaunchedEffect(quiet, shownOn) { if (quiet && shownOn === engine) { delay(CURTAIN_MS.toLong()); named = true; delay(QUIET_MS); quiet = false } else named = false }
    LaunchedEffect(Unit) {
        subStyle = runCatching { graph.catalog.subtitleStyle() }.getOrNull()?.also { styles.held = it; engine?.applySubtitleStyle(it) }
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
        var jumpedAt: Long? = null
        var calmFrom = 0L
        var pausedFrom = 0L
        while (isActive) {
            // Four updates a second while the timeline shows; one when the screen is clean, to spare the stick.
            delay(if (controls || quiet || scrubSec != null || undoLeft != null || askLeft != null) 250 else 1000)
            e.tick()
            val now = System.currentTimeMillis()
            // Buffering watch: seeks own the wait after them; a trigger lowers or asks.
            if (e.seeks != seeks) { seeks = e.seeks; jumpedAt = now; stalls.exempt() }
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
            if (!graph.demo && phase == Phase.Playing && e.begun && !e.full && (Stuck.reopen(e.stuckMs, reopens, e.msSinceLastByte, scrubSec != null) ||
                    app.aurora.silo.lounge.DeadLine.due(e.stuckMs, reopens, e.msSinceLastByte, !hlsNow && started?.plan?.delivery == "original_http", jumpedAt?.let { now - it }, scrubSec != null))) {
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
    // It stands until a key is pressed, or until the film goes on by itself.
    LaunchedEffect(engine?.halted) {
        val why = engine?.halted ?: return@LaunchedEffect
        Toast.stay(why); controls = true; lastInput = System.currentTimeMillis()
        snapshotFlow { engine?.halted }.first { it == null }
        Toast.hide(why)
    }
    // Tell Silo when the first picture shows, so the server owner sees how long starts take.
    LaunchedEffect(engine) {
        val e = engine ?: return@LaunchedEffect
        val s = session ?: return@LaunchedEffect
        snapshotFlow { e.playing && e.positionMs > 0 }.first { it }
        app.aurora.tv.Pulse.firstPicture()
        graph.scope.launch { s.firstFrame(e.stats.videoDecoder) }
    }
    // Subtitles stand clear of whatever stands at the foot of the picture.
    LaunchedEffect(engine, controls, quiet, panel) { engine?.liftSubtitles(when {
        panel == Panel.Audio || panel == Panel.SubTiming || panel == Panel.Speed || panel == Panel.More || panel == Panel.Episodes -> SHEET_SHARE
        controls || panel == Panel.Chapters -> BAR_SHARE
        quiet -> QUIET_SHARE
        else -> 0f
    }) }
    LaunchedEffect(controls, lastInput, engine?.playing, panel, scrubSec) {
        if (controls && engine?.playing == true && panel == Panel.None && scrubSec == null) { delay(HIDE_AFTER_MS); controls = false }
    }
    LaunchedEffect(engine?.playing, lastInput, panel, phase) {
        if (engine?.playing == false && panel == Panel.None && phase == Phase.Playing && scrubSec == null) {
            delay(10_000); controls = false; pausedInfo = true
        }
    }
    DisposableEffect(Unit) { onDispose { letGo.complete(Unit); finishSession() } }
    // Leaving the app ends the session cleanly; Fire TV may reclaim memory while away.
    // Leaving the app (Home, or the Fire OS screensaver after a long pause) ends the stream and frees the decoder,
    // but keeps this page. Coming back reopens the stream paused at the same second, as Netflix does.
    var stoppedAt by rememberSaveable { mutableStateOf<Double?>(null) }
    // When the app left, and whether the film was playing or still loading then.
    var stoppedWhen by rememberSaveable { mutableLongStateOf(0L) }
    var stoppedPlaying by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // The film is over and its session closed: nothing to stop, and nothing to reopen on the way back.
        if (phase == Phase.FilmEnd || phase == Phase.SeriesEnd || phase == Phase.NextMissing) return@LifecycleEventEffect
        // Parked: the stream is closed already and the place is kept on this page.
        if (phase is Phase.Parked) return@LifecycleEventEffect
        // Over already, with the next one waiting for a press: the way back leads to the last seconds, not past them.
        val at = if (engine != null && (phase == Phase.Playing || phase is Phase.Stalled)) srcPos().let { p -> val d = srcDuration(); if (d > 60) minOf(p, d - 10) else p } else req.startAt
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
            // Nothing to skip while the curtain hangs: the button comes with the picture.
            if (liftedOn !== engine) null else segments.firstOrNull { m -> p >= m.start && p < m.end - 2 && m !== endCredits && !(m.kind == "intro" && introMode == "never") && !(m.kind == "recap" && settings.skipRecap == "never") && !(m.kind == "credits" && settings.skipCredits == "never") }
                ?.let { m -> m to skipLabel(m.kind) }
        }
    }
    val dur = if (w != null) srcDuration() else 0.0
    val chapters = (version ?: w?.versions?.firstOrNull())?.chapters.orEmpty().filter { it.end > it.start }
    // What Up opens: the chapters, or even steps through a film whose file has none.
    val stops = remember(chapters, dur) { Stops.of(chapters, dur) }
    // One key told as the film starts, once its opening line has gone and while nobody is busy.
    var tip by remember { mutableStateOf<KeyTip?>(null) }
    val jumps by rememberUpdatedState(stops.any)
    LaunchedEffect(Unit) {
        if (graph.kids || settings.simpleMode || channelId != null) return@LaunchedEffect
        snapshotFlow { phase == Phase.Playing && engine?.playing == true && (engine?.positionMs ?: 0) > 0 && !quiet && !controls && panel == Panel.None && skip == null }.first { it }
        delay(1_500)
        tip = KeyTip.next(context, jumps)
        tip?.let { delay(Toast.time(it.text, app.aurora.tv.ui.components.readsAloud(context))) }
        tip = null
    }
    val tiles = remember(trick) { trick?.let { t -> TilePictures(context.applicationContext, t) { graph.catalog.imageUrl(it) } } }
    // With "keep credits" the next-episode card waits for the last seconds, so post-credit scenes play out.
    val keepCredits = settings.keepCredits
    // Without a marker, Silo's "Next Up opens" setting decides: 30 seconds unless the profile changed it.
    val promptSeconds = graph.features.nextPromptSeconds
    val inCredits by remember(dur, credits, keepCredits, promptSeconds) {
        derivedStateOf { NextUp.open(pos(), dur, credits?.start, promptSeconds, keepCredits) }
    }
    val postPlay = next != null && phase == Phase.Playing && (lastFrame || (inCredits && !postPlayDismissed))
    // Wound back out of the credits, the card is due again when they come.
    LaunchedEffect(inCredits) { if (!inCredits) { postPlayDismissed = false; noCount = false } }
    // The next one's picture and lettering are fetched while this one plays, so its curtain is never bare.
    LaunchedEffect(next?.id, inCredits) {
        val n = next ?: return@LaunchedEffect
        // On disk while the film runs, and in memory only as its end comes: a whole picture is eight megabytes.
        val url = graph.catalog.imageUrl(pictureOf(n)) ?: return@LaunchedEffect
        val ask = ImageRequest.Builder(context).data(url).memoryCacheKey(url)
        SingletonImageLoader.get(context).enqueue((if (inCredits) ask else ask.memoryCachePolicy(coil3.request.CachePolicy.DISABLED)).build())
    }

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
        Toast.stay("Sleep timer: playback stopped. Your place is saved.")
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
            "recap" -> settings.skipRecap != "never" && (settings.skipRecap == "auto" || profile?.autoSkipRecap == true || f.autoSkipRecap)
            // A film with a scene in its credits keeps them.
            "credits" -> settings.skipCredits != "never" && f.autoSkipCredits && stinger == Stinger.None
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
    // On the bare picture Skip intro has the focus, from the first second, and is the one button that ever takes OK unasked.
    // With the bar up it waits above the time line.
    val rootFocus = remember { FocusRequester() }
    val takesOk = skip?.first?.kind == "intro" && jumpedFrom == null
    LaunchedEffect(takesOk, controls, phase, panel) { if (takesOk && !controls && phase == Phase.Playing && panel == Panel.None) skipFocus.focusSoon() }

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
            if (sh == null) { Toast.show("Couldn’t reach Silo. Try again."); nav.back(); return@launch }
            shuffle = sh
            req = PlayRequest(sh.current.id, startAt = 0.0, shuffleId = sid, incognito = incognito)
        }
    }

    // Ended: play on or go back to where the person came from.
    val ended by remember(e) { derivedStateOf { e?.ended == true } }
    LaunchedEffect(ended) {
        // Countdown Off, or the credits chosen over it: the last frame stands and the next one waits for OK.
        val autoNext = AutoNext.seconds(settings, graph.features) > 0
        if (!ended) lastFrame = false else when {
            channelId != null -> tuneTo(channel)
            sleepChoice == -1 -> nav.back()
            next != null && !postPlayDismissed && autoNext && !noCount && !cardHeld -> playNext(true)
            next != null -> { controls = false; scrubSec = null; lastFrame = true }
            filmEndPage -> { finishSession(); phase = Phase.FilmEnd }
            // Something may follow, and nobody could say what: said here, with another try.
            nextLost -> { finishSession(); phase = Phase.NextMissing }
            // Only when Silo confirms nothing follows: a look which fails says so.
            seriesEndPage -> when (w?.let { isLastEpisode(graph.catalog, it) }) {
                true -> { finishSession(); phase = Phase.SeriesEnd }
                null -> { nextLost = true; finishSession(); phase = Phase.NextMissing }
                else -> nav.back()
            }
            else -> nav.back()
        }
    }

    // ---------------------------------------------------------------- keys
    /** The button standing over the film which nobody asked for, and which waits one press Up away: OK goes on meaning pause. */
    val waits: FocusRequester? = when {
        jumpedFrom != null && (controls || !jumpedInStrip) -> jumpFocus
        skip != null -> skipFocus.takeIf { controls || !takesOk }
        skipUndo != null -> skipUndoFocus
        breakAsk -> breakFocus
        undoLeft != null || askLeft != null -> offerFocus
        else -> null
    }
    fun showControls(focusScrub: Boolean = false) {
        controls = true; quiet = false; overPicture = false; touch()
        scope.launch { delay(16); (if (focusScrub) scrubFocus else playFocus).focusSoon() }
    }
    /** The film with nothing over it, as it was before the chapters or a sheet. */
    fun barePicture() {
        overPicture = false; controls = false; touch()
        scope.launch { delay(16); (if (takesOk) skipFocus else rootFocus).focusSoon() }
    }
    /** Puts a sheet away, and focus where it belongs: on the card for what follows, on the bare film it was opened over, else on the bar. */
    fun closePanel() { panel = Panel.None; lookList = null; if (postPlay) { touch(); scope.launch { delay(16); nextFocus.focusSoon() } } else if (overPicture) barePicture() else showControls() }
    fun togglePause() {
        val en = engine ?: return
        if (en.playing || en.waiting) en.pause() else en.play()
        touch()
    }
    /** The chapters over the film, which plays on. Opened from the bare picture, they give it back when they close. */
    fun openStrip() { KeyTip.known(context, KeyTip.Up); overPicture = !controls; quiet = false; panel = Panel.Chapters; touch() }
    fun closeStrip() {
        panel = Panel.None
        if (overPicture) barePicture() else showControls()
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
    fun skipNow() { val m = skip?.first ?: return; skipped["${m.kind}@${m.start}"] = true; seekSource(m.end); touch() }
    /** The film went from [from] to [to] by hand. */
    fun jumped(from: Double, to: Double, strip: Boolean = false) {
        jumpedInStrip = strip
        val home = jumpedFrom ?: from
        jumpedFrom = home.takeIf { kotlin.math.abs(to - home) >= JumpBack.FAR_S }
        jumpedAt = System.currentTimeMillis()
    }
    LaunchedEffect(jumpedAt, jumpedFrom != null, phase) {
        if (jumpedFrom != null && phase == Phase.Playing) { delay(JumpBack.STAYS_MS); val had = waitHeld; jumpedFrom = null; if (had) (if (controls) scrubFocus else rootFocus).focusSoon() }
    }
    // Started over: the place it stood at is one press Up away, like any far jump's. The server has let go of it by now.
    var opened by remember(req.contentId) { mutableStateOf(false) }
    LaunchedEffect(phase, watch?.id) {
        val w = watch ?: return@LaunchedEffect
        if (opened || phase != Phase.Playing || w.id != req.contentId) return@LaunchedEffect
        opened = true
        if (req.startAt == 0.0 && !w.played && w.resumeSeconds >= JumpBack.FAR_S) { jumpedInStrip = false; jumpedAt = System.currentTimeMillis(); jumpedFrom = w.resumeSeconds }
    }
    fun jumpBack() {
        // The press which made the jump may come twice.
        if (System.currentTimeMillis() - jumpedAt < JumpBack.DEAF_MS) return
        val home = jumpedFrom ?: return
        jumpedFrom = null; touch()
        if (seekSource(home)) refocus = scrubFocus
        else if (controls) scope.launch { delay(16); scrubFocus.focusSoon() }
    }
    fun undoSkip() { val m = skipUndo ?: return; skipUndo = null; seekSource(m.start); touch() }
    /** The button of a buffering note, pressed with OK like every button on the film. Menu stays sound and subtitles. */
    fun takeOffer() { if (undoLeft != null) restoreQuality() else if (askLeft != null) { askLeft = null; lowerQuality(undo = false) } }
    /** The look changes on the film at once and is saved when the presses stop. Not saved, it goes back and says so. */
    fun changeStyle(to: app.aurora.silo.SubtitleStyle) = styles.change(to)
    fun startBreak() { breakAsk = false; engine?.pause(); controls = false; panel = Panel.None; breakLeft = 10 * 60_000L }
    fun endBreak() { breakLeft = null; engine?.play(); touch(); runCatching { rootFocus.requestFocus() } }
    // Down from the buttons: this title's people, and what else is part-watched. Kids mode and Simple mode leave the people out: a person is a page, and a page leads on.
    // An episode listed without its people borrows the series' own.
    val castShut = graph.kids || settings.simpleMode
    var seriesCast by remember(w?.seriesId) { mutableStateOf<List<app.aurora.silo.CastMember>>(emptyList()) }
    LaunchedEffect(w?.id) {
        if (w != null && seriesCast.isEmpty() && !castShut) seriesCast = borrowedCast(graph.catalog, w)
    }
    val moreCast = if (castShut) emptyList() else w?.cast.orEmpty().filter { it.personId != null }.ifEmpty { seriesCast.filter { it.personId != null } }.take(12)
    val moreItems = remember(w?.id, channelId) {
        if (channelId != null || w == null) emptyList()
        else graph.memoryHome().orEmpty().filter { it.isResumeRow || it.isNextUpRow }.flatMap { it.items }
            .distinctBy { it.seriesId ?: it.id }.filter { it.id != w.id && (it.seriesId == null || it.seriesId != w.seriesId) }.take(12)
    }
    fun setSleep(minutes: Int?) {
        sleepChoice = minutes
        sleepAt = minutes?.takeIf { it > 0 }?.let { System.currentTimeMillis() + it * 60_000L }
        Toast.show(when (minutes) { null -> "Sleep timer off"; -1 -> "Playback stops when this ${if (watch?.isEpisode == true) "episode" else "film"} ends"; else -> "Playback stops in $minutes minutes" })
    }
    val hasTracks = (started?.playing?.audioTracks?.size ?: 0) > 1 || started?.plan?.subtitle?.inventory?.isNotEmpty() == true || subsOnline || graph.demo

    // Back closes what's open first. On the loading curtain or an error, it leaves at once.
    BackHandler(enabled = phase == Phase.Playing && (breakLeft != null || panel != Panel.None || controls || waitHeld || scrubSec != null || (postPlay && !lastFrame) || (filmEndPage && atCredits))) {
        when {
            breakLeft != null -> endBreak()
            panel == Panel.Chapters -> closeStrip()
            panel == Panel.Audio && lookList != null -> lookList = null
            panel != Panel.None -> closePanel()
            scrubSec != null -> { scrubSec = null }
            // Off a button which waits, and on with the film.
            controls || waitHeld -> { controls = false; runCatching { rootFocus.requestFocus() } }
            // Back in a film's credits: the film end page first, and Back again leaves.
            filmEndPage && atCredits && !postPlay -> { finishSession(); phase = Phase.FilmEnd }
            else -> { postPlayDismissed = true; noCount = true; runCatching { rootFocus.requestFocus() } }
        }
    }
    // What could follow is looked for while the credits run, so the end page has it as it opens.
    LaunchedEffect(w?.id, filmEndPage && atCredits) { if (filmEndPage && atCredits) runCatching { graph.lounge.films() } }
    // Controls that hide themselves hand focus back to the screen, so the next press scrubs or pauses.
    LaunchedEffect(controls, takesOk, waits, breakLeft != null) { if (panel == Panel.None && !postPlay && !controls && !takesOk && !waitHeld && breakLeft == null && phase == Phase.Playing) rootFocus.focusSoon() }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { ev ->
                val code = ev.key.nativeKeyCode
                // A key on the remote is the viewer here: a play from outside goes ahead again.
                PlayGate.open()
                // A jump through the server is opening: more presses move where it lands. OK repeats the jump button pressed.
                val heading = seekingTo
                if (phase == Phase.Loading && heading != null && waited < OpeningWait.OFFER_MS) {
                    val step = when (code) {
                        AKey.KEYCODE_MEDIA_FAST_FORWARD -> graph.features.skipForwardSeconds.toDouble()
                        AKey.KEYCODE_MEDIA_REWIND -> -graph.features.skipBackSeconds.toDouble()
                        AKey.KEYCODE_DPAD_RIGHT -> graph.features.skipForwardSeconds.toDouble()
                        AKey.KEYCODE_DPAD_LEFT -> -graph.features.skipBackSeconds.toDouble()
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
                    if (ev.type == KeyEventType.KeyUp) { if (panel == Panel.Chapters) closeStrip() else if (panel == Panel.Audio && lookList != null) lookList = null else closePanel() }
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
                val onPausedPage = pausedInfo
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
                // A sheet gives way to a key which means something else. Work in hand (a search, a timing, a report) keeps the screen.
                val yields = phase == Phase.Playing && panel != Panel.FindSubs && panel != Panel.SubTiming && panel != Panel.Report
                fun sheet(p: Panel) { if (panel == p) closePanel() else { if (panel == Panel.None) overPicture = !controls && !postPlay; lookList = null; quiet = false; panel = p } }
                // On the way back to where a jump left from, the arrows go on jumping, and Down goes to the line.
                if (clear && controls && waitHeld && jumpedFrom != null) when (code) {
                    AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                        scrubSec = (srcPos() + scrubStep(0, code == AKey.KEYCODE_DPAD_RIGHT, graph.features.skipBackSeconds.toDouble(), graph.features.skipForwardSeconds.toDouble())).coerceIn(0.0, srcDuration())
                        scrubFocus.requestFocus(); return@onPreviewKeyEvent true
                    }
                    AKey.KEYCODE_DPAD_DOWN -> { scrubFocus.requestFocus(); return@onPreviewKeyEvent true }
                }
                when (code) {
                    // Sound and subtitles, from the film or from its bar, and away again. Never anything else in a film.
                    AKey.KEYCODE_MENU -> if ((clear && !postPlay) || (yields && panel == Panel.Audio)) {
                        if (ev.nativeKeyEvent.repeatCount == 0) { if (hasTracks) sheet(Panel.Audio) else if (!controls) showControls() else Toast.show("This title has one sound track and no subtitles.") }
                        true
                    } else false
                    // Remotes with their own keys for these: subtitles, stream details, the next and last thing.
                    AKey.KEYCODE_CAPTIONS -> { if (yields && ev.nativeKeyEvent.repeatCount == 0) { if (hasTracks) sheet(Panel.Audio) else Toast.show("This title has one sound track and no subtitles.") }; true }
                    AKey.KEYCODE_INFO -> { if (yields && ev.nativeKeyEvent.repeatCount == 0) sheet(Panel.Speed); true }
                    AKey.KEYCODE_CHANNEL_UP, AKey.KEYCODE_PAGE_UP -> if (clear && channelId != null) { surf(true); true } else false
                    AKey.KEYCODE_CHANNEL_DOWN, AKey.KEYCODE_PAGE_DOWN -> if (clear && channelId != null) { surf(false); true } else false
                    AKey.KEYCODE_MEDIA_NEXT -> { if (yields) { if (channelId != null) { panel = Panel.None; surf(true) } else if (next != null) { panel = Panel.None; playNext(false) } else Toast.show("Nothing follows this ${if (watch?.isEpisode == true) "episode" else "film"}.") }; true }
                    AKey.KEYCODE_MEDIA_PREVIOUS -> { if (clear) { if (channelId != null) surf(false) else previousPressed() }; true }
                    AKey.KEYCODE_MEDIA_STOP -> { nav.back(); true }
                    // Play plays, Pause pauses, and the key which is both does the other.
                    AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_MEDIA_PLAY, AKey.KEYCODE_MEDIA_PAUSE -> {
                        val parked = phase as? Phase.Parked
                        if (parked != null && code != AKey.KEYCODE_MEDIA_PAUSE) carryOn(parked.at)
                        // Over, with the next one on its card: Play plays that.
                        else if (lastFrame && clear) { if (code != AKey.KEYCODE_MEDIA_PAUSE) playNext(false) }
                        else if (phase == Phase.Playing) {
                            val runs = engine?.let { it.playing || it.waiting } == true
                            if (code == AKey.KEYCODE_MEDIA_PLAY_PAUSE || runs == (code == AKey.KEYCODE_MEDIA_PAUSE)) togglePause()
                            if (!controls && panel == Panel.None) showControls()
                        }
                        true
                    }
                    // No seeking while the stream loads: a hidden seek would land later. A sheet or the next one's card gives way to it.
                    AKey.KEYCODE_MEDIA_FAST_FORWARD, AKey.KEYCODE_MEDIA_REWIND -> if (!yields || engine == null || srcDuration() <= 0) true else {
                        panel = Panel.None; lookList = null
                        if (postPlay) { postPlayDismissed = true; noCount = true; lastFrame = false }
                        // Silo's rewind and fast-forward intervals, 10 and 30 seconds unless the profile changed them.
                        val step = if (code == AKey.KEYCODE_MEDIA_FAST_FORWARD) graph.features.skipForwardSeconds.toDouble() else -graph.features.skipBackSeconds.toDouble()
                        scrubSec = ((scrubSec ?: srcPos()) + step).coerceIn(0.0, srcDuration()); showControls(focusScrub = true); true
                    }
                    // A panel owns the arrows and OK while it is open, however it was opened: the Info and
                    // subtitles keys open one over a clean screen, with the controls still hidden.
                    // A buffering note takes the Menu key and no other: OK, the arrows and Back keep their meaning.
                    else -> if (!controls && phase == Phase.Playing && !postPlay && panel == Panel.None) {
                        when (code) {
                            AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                                // Netflix-style: left or right from a clean screen starts scrubbing.
                                scrubSec = (srcPos() + scrubStep(0, code == AKey.KEYCODE_DPAD_RIGHT, graph.features.skipBackSeconds.toDouble(), graph.features.skipForwardSeconds.toDouble())).coerceIn(0.0, srcDuration())
                                showControls(focusScrub = true); true
                            }
                            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> {
                                if (waitHeld || takesOk) false else {
                                    if (ev.nativeKeyEvent.repeatCount == 0) okDown = true
                                    else if (okDown && !okHeld) {
                                        okHeld = true
                                        val en = engine
                                        when {
                                            en == null || !en.playing -> Unit
                                            en.speedLocked -> if (!lockTold) { lockTold = true; Toast.show(SPEED_LOCKED_SHORT) }
                                            else -> { heldFrom = en.speed; en.changeSpeed(SpeedBook.HOLD); KeyTip.known(context, KeyTip.Hold) }
                                        }
                                    }
                                    true
                                }
                            }
                            // Up: the button which waits over the film, else the chapters, while the film plays on. Skip intro does not stand in the way.
                            AKey.KEYCODE_DPAD_UP -> when {
                                waitHeld -> false
                                waits != null -> { waits.requestFocus(); true }
                                stops.any -> { openStrip(); true }
                                else -> { showControls(); true }
                            }
                            // Down brings the controls, whatever else stands on the picture.
                            // From the paused page it goes to the faces themselves, as the line there says.
                            AKey.KEYCODE_DPAD_DOWN -> { if (onPausedPage && moreCast.isNotEmpty()) { controls = true; MoreHint.known(context); panel = Panel.More; touch() } else showControls(); true }
                            else -> false
                        }
                    } else false
                }
            }
            .focusRequester(rootFocus).focusable(),
    ) {
        e?.Surface(Modifier.fillMaxSize())

        // One curtain from the press to the first picture: it is never taken down for a black screen in between, and it fades to the film.
        val curtain = phase == Phase.Loading || (phase == Phase.Playing && shownOn !== e)
        // A title keeps the lettering it was opened with: an answer that comes later may leave it out, or name another.
        val letters = remember(req.contentId) { arrayOfNulls<String>(1) }
        // Never the film before: one frame of its name was enough to hold its lettering for the whole of this one.
        val titled = titledFor(req.contentId, watch, early, earlyFor, next) { knownNow(graph, nav, it, opened = it == initial.contentId) }?.let { t ->
            if (letters[0].isNullOrBlank()) letters[0] = t.logoUrl
            if (t.logoUrl == letters[0]) t else t.copy(logoUrl = letters[0])
        }
        AnimatedVisibility(curtain, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(app.aurora.tv.ui.theme.Motion.ms(CURTAIN_MS)))) {
            LoadingCurtain(titled, stage = stage, leaving = !curtain, picture = if (req.contentId == initial.contentId) from.picture ?: pictureOf(titled) else pictureOf(titled), house = House.name(settings.cinemaName, profile?.name), channel = channel,
                joining = req.startAt?.takeIf { channelId != null && it >= 60 }, jumpTo = seekingTo,
                waitedMs = waited, opened = phase == Phase.Playing,
                onRetry = { Trace.say("the viewer asks again after $waited ms of waiting for a stream"); letGo.complete(Unit); letGo = kotlinx.coroutines.CompletableDeferred(); reopen++ }, onBack = { nav.back() },
                note = { if (e != null && !graph.demo) WaitNote(e, started?.plan?.deliveredKbps) })
        }
        when (val ph = phase) {
            Phase.Loading -> Unit
            Phase.FilmEnd -> if (w != null) FilmEnd(w, onPlay = { film -> req = PlayRequest(film.playTarget) }, onDone = { nav.back() })
            Phase.SeriesEnd -> if (w != null) SeriesEnd(w, onPlay = { it -> req = PlayRequest(it.playTarget) }, onDone = { nav.back() })
            is Phase.NextMissing -> NextMissing(w, looking, nextTries, onRetry = {
                val at = w
                if (at != null) scope.launch {
                    looking = true
                    when (val f = lookForNext(at)) {
                        is NextLook.Found -> { touch(); if (req.shuffleId == null) req = PlayRequest(f.item.id, incognito = incognito) else playNext(false) }
                        NextLook.None -> if (seriesEndPage) phase = Phase.SeriesEnd else nav.back()
                        NextLook.Failed -> Unit
                    }
                    looking = false
                }
            }, onBack = { nav.back() })
            is Phase.Failed -> FailedCurtain(titled, ph.message,
                versions = if (ph.away || channelId != null || graph.kids) emptyList() else (w?.takeIf { it.id == req.contentId } ?: early)?.versions.orEmpty(),
                playing = started?.playing?.fileId ?: req.fileId,
                onVersion = { v -> Trace.say("another file picked after a fault"); req = req.copy(fileId = v.fileId, startAt = if (engine != null) srcPos() else req.startAt, audioTrackIndex = null, subtitleTrackIndex = null) },
                onLower = if (!ph.away && !noLower && engine != null && session?.canLower == true) ({
                    val observed = engine?.throughputKbps
                    changeQuality({ s, p -> s.lower(p, observed) }) { r -> if (r !is QualityChange.Lowered) { noLower = true; Toast.show("Your server has no lower quality for this one.") } }
                }) else null,
                onSignIn = if (ph.signIn && !graph.kids) ({ graph.signedOut = true }) else null,
                why = e?.errorFormat?.let { StreamFault.why(ph.message, version, it.sampleMimeType, it.width.coerceAtLeast(0)) },
                onRetry = { val at = if (engine != null) srcPos() else req.startAt; if (at != null) openAgain(at) else reopen++ }, onBack = { nav.back() })
            is Phase.Stalled -> StalledCurtain(w, ph.message, begun = e?.begun == true,
                canLower = !noLower && session?.canLower == true,
                onRestart = if (ph.playerStuck) ({
                    // Tell the server where the viewer is, then start the app again on this title's page.
                    val at = srcPos(); val s = session
                    Trace.say("the viewer restarts the app at ${at.toInt()} s")
                    scope.launch {
                        kotlinx.coroutines.withTimeoutOrNull(1_500) { withContext(NonCancellable) { runCatching { s?.stop(at, false) } } }
                        graph.store.seenAt = System.currentTimeMillis(); PlayerHealth.restart(context, w?.let { android.net.Uri.parse("${app.aurora.tv.Brand.KEY}://item/${it.seriesId ?: it.id}") })
                    }
                }) else null,
                onRetry = { reopens = 0; restarts = 0; Trace.say("the viewer asked for a fresh start"); openAgain(srcPos()) },
                onLower = {
                    reopens = 0; restarts = 0; phase = Phase.Playing
                    val observed = engine?.throughputKbps
                    changeQuality({ s, p -> s.lower(p, observed) }) { r ->
                        Trace.say("lower quality from the choice screen: ${r::class.simpleName}")
                        if (r is QualityChange.Lowered) Toast.show("Quality lowered") else { noLower = true; Toast.show("Can’t lower quality for this video") }
                    }
                },
                onBack = { nav.back() })
            Phase.StillWatching -> StillWatching(w, onContinue = { touch(); phase = Phase.Playing; req = PlayRequest(next!!.id, incognito = incognito) }, onBack = { nav.back() })
            is Phase.Thin -> ThinLinePage(titled, ph.between, onAnswer = { touch(); ph.answer.complete(it) }, onBack = { nav.back() })
            is Phase.Parked -> ParkedCurtain(w, ph.at, onPlay = { carryOn(ph.at) }, onBack = { nav.back() })
            Phase.Playing -> Unit
        }

        if (e != null && w != null && phase == Phase.Playing) {
            if (e.buffering && !curtain) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                // A wait shows as a wait, controls up or not. Only a pause somebody pressed hides the spinner behind the controls.
                if (!controls || e.wantsPlay) Spinner(44.dp)
                // A wait of three seconds or more says where it comes from: the server, the connection or this device.
                if (!graph.demo) WaitNote(e, started?.plan?.deliveredKbps)
            }
            // Below the header while the controls show: the title, the clock and the Incognito line stand there.
            SubtitleFaultNote(e, Modifier.align(Alignment.TopCenter).padding(top = if (controls || quiet) 72.dp else 0.dp))

            // While the bar leaves, it keeps the shape it had.
            var opened by remember { mutableStateOf(false) }
            if (controls || quiet) opened = controls
            val soft = app.aurora.tv.ui.theme.Motion.soft<Float>()
            AnimatedVisibility((controls || (quiet && named)) && panel == Panel.None && !postPlay, enter = fadeIn(soft), exit = fadeOut(soft)) {
                Controls(
                    w = w, e = e, pos = pos, dur = dur, scrubSec = scrubSec, trick = trick, next = next, open = opened, hint = if (!hint) null else if (moreItems.isEmpty()) "Cast" else if (moreCast.isEmpty()) "Continue Watching" else "Continue Watching and cast",
                    hasTracks = hasTracks,
                    chapters = chapters,
                    marks = segments.ifEmpty { listOfNotNull(credits?.let { MarkerSegment("credits", it.start, it.end) }) },
                    sleep = when { sleepChoice == -1 -> "Stops when this ends"; else -> sleepLeft?.let { "Sleep in ${SleepTimer.label(it)}" } },
                    channel = channel, onSurf = ::surf,
                    playFocus = playFocus, scrubFocus = scrubFocus,
                    back = graph.features.skipBackSeconds.toDouble(), forward = graph.features.skipForwardSeconds.toDouble(),
                    onPlayPause = ::togglePause,
                    onScrub = { s -> scrubSec = s?.coerceIn(0.0, dur); touch() },
                    onCommitScrub = { scrubSec?.let { to -> val from = srcPos(); jumped(from, to); if (seekSource(to)) refocus = scrubFocus; peekSubtitles(from, to) }; scrubSec = null },
                    onPanel = { if (it == Panel.Chapters) openStrip() else { panel = it; touch() } },
                    // Up from the time line: the button standing above it, else the chapters.
                    onUp = when {
                        waits != null -> ({ waits.requestFocus(); Unit })
                        stops.any -> ::openStrip
                        else -> null
                    },
                    // From the buttons Up goes straight to a button which stands over them, one press away.
                    onSkip = waits?.let { w -> ({ w.requestFocus(); Unit }) },
                    onStrip = if (stops.any) ::openStrip else null,
                    onMore = if (moreCast.isNotEmpty() || moreItems.isNotEmpty()) ({ MoreHint.known(context); panel = Panel.More; touch() }) else null,
                    onNext = { playNext(false) },
                    onSleep = { sleepOnly = true; panel = Panel.Speed; touch() },
                    onBack = { nav.back() },
                )
            }

            // One line at the top at a time, the one that matters most now: below the header while it shows, so nothing is written over anything.
            Box(Modifier.align(Alignment.TopCenter).padding(top = if (controls || quiet) 104.dp else G.safeTop)) {
                val bareTip = tip?.takeIf { !controls && !quiet && panel == Panel.None && !postPlay && breakLeft == null }
                when {
                    heldFrom != null -> FilmNote("${SpeedBook.label(SpeedBook.HOLD)} while you hold OK", icon = Icons.speed)
                    stingerShown && stingerNote != null && panel == Panel.None && breakLeft == null -> FilmNote(stingerNote, icon = Icons.reel)
                    incognito && controls && panel == Panel.None -> FilmNote("Incognito: not saved to your history", icon = Icons.eyeOff)
                    bareTip != null -> FilmNote(bareTip.text)
                    modeNote != null -> FilmNote("Display $modeNote")
                }
            }

            // What stands low on the right rises with the bar, on the bar's own spring.
            val foot by androidx.compose.animation.core.animateDpAsState(when { controls -> if (hint && (moreCast.isNotEmpty() || moreItems.isNotEmpty())) BAR_H else BAR_H - HINT_H; quiet && named -> 96.dp; else -> G.safeBottom + 24.dp }, app.aurora.tv.ui.theme.Motion.soft(), label = "foot")
            val low = Modifier.onFocusChanged { waitHeld = it.hasFocus && waits != null }.align(Alignment.BottomEnd).padding(end = G.safeX).offset { IntOffset(0, -foot.roundToPx()) }
            val sk = skip
            val su = skipUndo
            when {
                panel != Panel.None || postPlay || breakLeft != null -> Unit
                // After a long jump: where it left from, one press Up away. The focus stays where it was, so OK goes on meaning pause.
                jumpedFrom != null && (controls || !jumpedInStrip) -> {
                    Box(low) { FilmButton("Back to ${clock(jumpedFrom ?: 0.0)}", Icons.restart, jumpFocus, up = true, onClick = ::jumpBack) }
                    LetGo { waitHeld = false }
                }
                sk != null -> { Box(low) { FilmButton(sk.second, focus = skipFocus, up = waits != null, onClick = ::skipNow) }; LetGo { waitHeld = false } }
                // After an automatic skip: what was skipped, and a way back to it.
                su != null -> {
                    Row(low, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilmNote(AutoSkip.done(su.kind))
                        FilmButton(AutoSkip.undo(su.kind), Icons.restart, skipUndoFocus, up = true, onClick = ::undoSkip)
                    }
                    LetGo { waitHeld = false }
                }
                // The break, offered as the film passes its middle. It waits behind a skip button.
                breakAsk -> {
                    Box(low) { FilmButton("Intermission: take 10 minutes", Icons.clock, breakFocus, up = true) { startBreak() } }
                    LetGo { waitHeld = false }
                }
                // Buffering: what happened, and the one thing to do about it, on a button like the others.
                undoLeft != null || askLeft != null -> {
                    val lowered = undoLeft != null
                    Row(low, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilmNote(if (lowered) "Quality lowered to stop the buffering" else "This keeps buffering")
                        FilmButton(if (lowered) "Restore it" else "Lower the quality", if (lowered) Icons.restart else null, offerFocus, up = true, onClick = ::takeOffer)
                    }
                    LetGo { waitHeld = false }
                }
            }

            val ch = channel
            if (ch != null && channelNote && !controls && panel == Panel.None) ChannelBanner(ch, w, graph.lounge.tune(ch)?.next?.takeIf { it.item.id != w.id })

            if (pausedInfo && !postPlay && !controls && panel == Panel.None && !e.playing && !e.wantsPlay && breakLeft == null) PausedInfo(w, cast = moreCast.isNotEmpty(), at = srcPos(), of = srcDuration(), speed = e.speed)

            if (postPlay && panel == Panel.None && breakLeft == null) PostPlay(next!!, seconds = if (noCount) 0 else AutoNext.seconds(settings, graph.features), focus = nextFocus, playing = e.playing || lastFrame, over = lastFrame,
                // The switch stands on the card it is about. A channel has its schedule, and a film nothing to switch.
                autoplay = if (w.isEpisode && channelId == null) AutoNext.seconds(settings, graph.features) > 0 else null,
                onAutoplay = { on -> noCount = false; touch(); scope.launch { if (!AutoNext.choose(graph, if (on) settings.nextCountdown.takeIf { it > 0 } ?: 10 else 0)) Toast.show("Couldn’t save that to Silo. Autoplay is as it was.") } },
                onPlay = { playNext(false) },
                onAuto = { playNext(true) }, onHeld = { cardHeld = it },
                onCredits = { if (lastFrame) nav.back() else { postPlayDismissed = true; noCount = true; touch(); runCatching { rootFocus.requestFocus() } } },
                // A shuffle swaps the title it announced for another pick.
                onAnother = req.shuffleId?.let { sid -> {
                    val n = next
                    if (n != null) scope.launch {
                        val sh = runCatching { graph.catalog.skipShuffle(sid, n.id) }.getOrNull()
                        if (sh == null || sh.next.id == n.id) Toast.show("Nothing else to pick right now.") else { shuffle = sh; next = sh.next.takeIf { it.id != watch?.id }; touch() }
                    }
                } })

            if (liveStats && panel == Panel.None && breakLeft == null) LiveStatsCorner(e, started, Modifier.align(Alignment.TopStart).padding(start = G.contentX, top = if (controls || quiet) 144.dp else G.safeTop))

            // The film itself is the sample: with no subtitles on, one line stands on it while their look is chosen.
            if (panel == Panel.Audio && lookSample && subtitle == null) app.aurora.tv.ui.screens.SubtitlePreview(subStyle ?: app.aurora.silo.SubtitleStyle(), "This is how they look.", Modifier.fillMaxSize(), covered = SHEET_SHARE, widest = 450.dp)

            when (panel) {
                Panel.More -> MoreSheet(moreCast, moreItems,
                    // The place is kept with the page, so Back from a person or another title returns to this minute.
                    onPerson = { p -> p.personId?.let { id -> nav.replace(app.aurora.tv.ui.nav.Route.Player(req.copy(startAt = srcPos()))); nav.go(app.aurora.tv.ui.nav.Route.Person(id, p.name)) } },
                    onItem = { panel = Panel.None; req = PlayRequest(it.playTarget) })
                Panel.Audio -> AudioSubtitlePanel(
                    started, subtitle, style = subStyle ?: app.aurora.silo.SubtitleStyle(),
                    onStyle = ::changeStyle, list = lookList, onList = { lookList = it }, onLook = { lookSample = it },
                    lastLanguage = remember(panel) { SubtitleMemory.last(context, graph.store.profile?.id) }, myLanguage = profile?.subtitleLanguage,
                    demoSubs = graph.demo, online = subsOnline && (version ?: w.versions.firstOrNull()) != null,
                    audioPick = audioPick,
                    demoAudio = if (graph.demo) w.versions.firstOrNull()?.audioTracks.orEmpty() else emptyList(),
                    onFind = { panel = Panel.FindSubs },
                    onTiming = if (syncOn && (subtitle?.syncKey != null || (graph.demo && subtitle != null)) && (version ?: w.versions.firstOrNull()) != null) ({ panel = Panel.SubTiming }) else null,
                    // The sheet stays: the film changes behind it, and a second look costs no second trip. Where the server must make the stream anew, the curtain hangs for it and the sheet is there again after.
                    onAudio = { idx ->
                        carryAudio = version?.audioTracks?.getOrNull(idx)
                        // Keep the pick for the rest of the series, here and on other screens.
                        w.seriesId?.takeIf { !graph.demo }?.let { sid -> val t = carryAudio; graph.scope.launch { runCatching { graph.catalog.saveAudioPref(sid, idx, t) } } }
                        // A direct stream carries every audio track: switch here. A transcode needs a new session.
                        if (e.showAudio(idx, version?.audioTracks?.size ?: 0)) audioPick = idx
                        else req = req.copy(startAt = srcPos(), audioTrackIndex = idx)
                    },
                    onSubtitle = { t ->
                        t?.language?.let { SubtitleMemory.keep(context, graph.store.profile?.id, it) }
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
                    part = if (sleepOnly) PlaybackPart.Sleep else playbackPart, onPart = { playbackPart = it; if (it != PlaybackPart.Sleep) sleepOnly = false },
                    atChoice = sleepOnly, onUsed = { settings.playbackPart = it.name },
                    onSpeed = { sp ->
                        // The line beside the choices says why they are locked.
                        if (!e.speedLocked || sp == 1f) {
                            e.changeSpeed(sp)
                            // Kept for the series: the next episode, tonight or next week, starts at this speed.
                            w.seriesId?.let { sid ->
                                settings.seriesSpeeds = SpeedBook.put(settings.seriesSpeeds, sid, sp)
                                Toast.show(if (sp == 1f) "Normal speed for ${w.seriesTitle ?: "this series"}" else "${SpeedBook.label(sp)} for every episode of ${w.seriesTitle ?: "this series"}")
                            }
                        }
                    },
                    onNight = { if (!e.setNightMode(!e.nightMode)) Toast.show(SOUND_LOCKED) },
                    onVoices = { v -> if (!e.setVoices(v)) Toast.show(SOUND_LOCKED) },
                    countdown = if (w.isEpisode && channelId == null) AutoNext.seconds(settings, graph.features) else null,
                    onCountdown = { s -> scope.launch { Toast.show(if (AutoNext.choose(graph, s)) AutoNext.words(s) else "Couldn’t save that to Silo. Autoplay is as it was.") } },
                    formats = streamBadges(started, graph.demo),
                    fit = fit, onFit = { f -> fit = f; settings.pictureFit = f.key; Toast.show("Picture: ${f.label}") },
                    live = liveStats, onLive = { liveStats = !liveStats; settings.liveStats = liveStats },
                    // A channel plays what its schedule says, and Kids mode keeps the panel short.
                    versions = if (channelId != null || graph.kids) emptyList() else w.versions,
                    // What Silo says it plays wins: it may have chosen another file than the one asked for.
                    fileId = version?.fileId,
                    onVersion = { v ->
                        touch()
                        Toast.show("Playing ${app.aurora.tv.ui.screens.versionLabel(v)}")
                        req = req.copy(fileId = v.fileId, startAt = srcPos(), audioTrackIndex = null, subtitleTrackIndex = null)
                    },
                    sleep = sleepChoice, sleepLeft = sleepLeft, episode = w.isEpisode, onSleep = { setSleep(it); if (sleepOnly) closePanel() },
                    onChapters = if (w.isEpisode && stops.any) ::openStrip else null,
                    onReport = if (graph.features.issues != null && !graph.kids) ({ panel = Panel.Report }) else null,
                    quality = session?.quality ?: "auto", lowered = session?.lowered == true,
                    onQuality = if (graph.demo) null else ({ label ->
                        val s = session
                        when {
                            s == null -> Unit
                            label == "auto" && s.lowered -> restoreQuality()
                            label == s.quality -> Unit
                            else -> {
                                undoLeft = null; askLeft = null; answered = null
                                val name = started?.plan?.qualities?.firstOrNull { it.label == label }?.name ?: "Auto"
                                changeQuality({ ss, p -> ss.pick(p, label) }) { r ->
                                    Toast.show(if (r is QualityChange.Changed) "Quality: $name" else "Couldn’t change the quality. Try again.")
                                }
                            }
                        }
                    }),
                )
                Panel.Report -> ReportProblemPanel(w, fileId = (version ?: w.versions.firstOrNull())?.fileId, positionMs = (srcPos() * 1000).toLong(),
                    sessionId = started?.sessionId?.takeIf { !graph.demo }) { panel = Panel.None; showControls() }
                // The episode playing now closes the strip and leaves the film running.
                Panel.Episodes -> EpisodesStrip(w) { id, from -> panel = Panel.None; if (id == w.id) showControls() else { touch(); req = PlayRequest(id, startAt = from, incognito = incognito) } }
                Panel.Chapters -> ChaptersStrip(stops, pos, w, tiles) { c -> val to = if (c.start > 0) c.start + 0.5 else 0.0; jumped(srcPos(), to, strip = true); seekSource(to); closeStrip() }
                Panel.FindSubs -> FindSubtitlesPanel((version ?: w.versions.firstOrNull())?.fileId.orEmpty(), w, busy = fetching, onFetch = { res, failed ->
                    val file = (version ?: w.versions.firstOrNull())?.fileId.orEmpty()
                    val name = langName(res.language) ?: "The new"
                    fetching = true
                    scope.launch {
                        val e1 = try { withContext(NonCancellable) { graph.catalog.downloadSubtitle(file, res) }; null } catch (c: CancellationException) { throw c } catch (x: Exception) { x }
                        fetching = false
                        val waiting = panel == Panel.FindSubs
                        when {
                            watch?.id != w.id -> Unit
                            e1 != null -> if (waiting) failed(friendly(e1)) else Toast.show("Couldn’t get the $name subtitles. ${friendly(e1)}")
                            else -> {
                                if (waiting) panel = Panel.None
                                SubtitleMemory.keep(context, graph.store.profile?.id, res.language)
                                wantSubLanguage = res.language
                                Toast.show("$name subtitles are on")
                                if (graph.demo) { val t = SubtitleTrack("demo-${res.language}", 99, "srt", res.language, null); subtitle = t; e.showSubtitle(t); if (waiting) showControls() }
                                else { if (waiting) refocus = playFocus; req = req.copy(startAt = srcPos()) }
                            }
                        }
                    }
                }, onLeave = {
                    // The server goes on fetching: say so, and the film carries on meanwhile.
                    Toast.show("Still getting the subtitles. They come on when they are here.")
                    panel = Panel.None; showControls()
                })
                Panel.SubTiming -> SubtitleTimingPanel((version ?: w.versions.firstOrNull())?.fileId.orEmpty(), subtitle?.syncKey ?: subtitle?.trackId.orEmpty(), subtitle,
                    base = timingBase, onBase = { timingBase = it }, onShift = { by -> e.shiftSubtitles(by) }, onLeft = { file, key, to, was, scale, etag, live ->
                        // Left with Back: what the eye settled on is kept, and said, with the way back to where it was.
                        graph.scope.launch(kotlinx.coroutines.Dispatchers.Main) {
                            val ok = runCatching { graph.catalog.setSubtitleTiming(file, key, to, scale, etag ?: runCatching { graph.catalog.subtitleSync(file, key).etag }.getOrNull()) }.isSuccess
                            Toast.show(if (ok) "Subtitles: ${timingText(to).lowercase()}, and kept so. Subtitle timing puts them back." else "Couldn’t keep the subtitle timing. It is as it was.")
                            if (engine === e) { if (!ok) e.shiftSubtitles(was - (timingBase ?: 0)) else if (!live && !graph.demo) { refocus = playFocus; req = req.copy(startAt = srcPos()) } }
                        }
                    }) { live ->
                    panel = Panel.None
                    // Already right on the film: only the server's copy changed. Otherwise the subtitle is served again, from where the film is.
                    if (live || graph.demo) showControls() else { refocus = playFocus; req = req.copy(startAt = srcPos()) }
                }
                Panel.None -> Unit
            }

            breakLeft?.let { left -> IntermissionCurtain(w, left, onResume = { endBreak() }, onMore = { breakLeft = left + 5 * 60_000L }) }
        }

        // One name over the curtain and the film: from the page to the middle, and from there to the bar's corner, always lit.
        val barUp = phase == Phase.Playing && (controls || quiet) && panel == Panel.None && !postPlay && breakLeft == null
        // Back takes it the same way home.
        val mine = remember { nav.here }
        androidx.compose.runtime.SideEffect { app.aurora.tv.ui.nav.Lift.home = titled?.let { app.aurora.tv.ui.nav.Lift.Home(mine, it, inBar = curtain || barUp) } }
        if (titled != null) StageName(titled, stage,
            at = when { !curtain || seekingTo != null -> NameAt.Bar; onPage && req.contentId == initial.contentId -> NameAt.Page; else -> NameAt.Centre },
            seen = curtain || barUp, from = from.name?.takeIf { req.contentId == initial.contentId }, barDrop = if (channel != null) CHANNEL_LINE else 0.dp)

        // The sleep timer's last 45 seconds: the picture goes dark by degrees.
        sleepLeft?.let { left ->
            val dim = SleepTimer.dim(left)
            if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim * 0.94f))) {
                T("Sleep timer. Press any button to keep watching.", Type.title, Modifier.align(Alignment.BottomCenter).padding(bottom = G.safeBottom + 32.dp), color = G.ink)
            }
        }
    }
    // Back from a jump through the server, focus sits where the jump was pressed, so the next press jumps again.
    LaunchedEffect(phase) {
        delay(16)
        if (phase == Phase.Loading) rootFocus.focusSoon()
        if (phase == Phase.Playing) {
            val to = refocus; refocus = null
            when {
                // A sheet which came back with the new stream holds its own focus.
                panel != Panel.None || postPlay -> Unit
                to != null && to.focusSoon() -> Unit
                controls -> playFocus.focusSoon()
                skip != null -> skipFocus.focusSoon()
                else -> rootFocus.focusSoon()
            }
        }
    }
    // Whoever stands on another button of the card while it counts is choosing: the end of the file does not take the focus from them.
    var cardUp by remember { mutableStateOf(false) }
    LaunchedEffect(postPlay, lastFrame) {
        if (postPlay && panel == Panel.None && !(cardUp && !noCount && AutoNext.seconds(settings, graph.features) > 0)) { controls = false; nextFocus.focusSoon() }
        cardUp = postPlay
    }
}

internal fun skipLabel(kind: String) = when (kind) {
    "intro" -> "Skip intro"
    "recap" -> "Skip recap"
    "credits" -> "Skip credits"
    "preview" -> "Skip preview"
    else -> "Skip"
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

internal fun fmtSpeed(s: Float) = if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()

// ---------------------------------------------------------------- overlays

/** A few seconds after a channel's film starts: which channel, what is on and what follows. */
@Composable
private fun ChannelBanner(channel: Channel, w: Item, next: app.aurora.silo.lounge.Programme?) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))))
        Row(Modifier.padding(start = G.contentX, top = G.safeTop + 4.dp), verticalAlignment = Alignment.CenterVertically) {
            T(channel.number.toString(), Type.marquee, color = filmLight(), size = 40.sp)
            Gap(w = 16.dp)
            Column {
                T(channel.name, Type.marquee, size = 28.sp)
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
            Gap(h = 16.dp)
            T(clock(leftMs / 1000.0), Type.marquee, size = 40.sp)
            T("The film starts again at ${ShowTimes.clock(java.time.LocalTime.now().plusSeconds(leftMs / 1000).toKotlinLocalTime())}", Type.meta)
            Gap(h = 24.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Back to the film", Icons.play, onClick = onResume, focusRequester = fr)
                PillButton("5 more minutes", Icons.plus, onClick = onMore)
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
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
        T(it, Type.label, modifier.padding(top = 32.dp).plate().padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, color = G.onArt, maxLines = 2)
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
        T(it, Type.label, Modifier.padding(top = 12.dp).plate().padding(horizontal = 16.dp, vertical = 8.dp), color = G.onArt, maxLines = 1)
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
    Column(modifier.background(Color(0xCC000000), RoundedCornerShape(G.rSmall)).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

/** "en" and "eng" are the same language, and so are "fre", "fra" and "fr". */
internal fun sameLang(a: String, b: String): Boolean {
    fun iso3(x: String): String { val t = BIBLIOGRAPHIC[x.trim().lowercase()] ?: x.trim(); return runCatching { java.util.Locale.forLanguageTag(t).isO3Language }.getOrNull()?.ifEmpty { null } ?: t.lowercase() }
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

/** One choice in a list: a row of the player's sheets, for the panels which share its make. */
@Composable
fun OptionRow(label: String, selected: Boolean, fr: FocusRequester? = null, toggle: Boolean = false, onClick: () -> Unit) =
    SheetRow(label, chosen = selected && !toggle, value = if (toggle) (if (selected) "On" else "Off") else null, fr = fr, spoken = if (toggle) "$label, ${if (selected) "on" else "off"}" else if (selected) "$label, chosen" else null, onClick = onClick)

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
    code.contains("container", true) -> "The file’s container needs repackaging; picture and sound stay untouched."
    code.contains("audio", true) -> "The sound format needs converting for this Fire TV."
    code.contains("video", true) || code.contains("codec", true) -> "The picture format needs converting for this Fire TV."
    code.contains("bitrate", true) || code.contains("quality", true) -> "Your quality setting caps the bitrate."
    code.contains("subtitle", true) -> "The chosen subtitle is drawn into the picture."
    else -> code.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/** Shown after a while paused: what is on, and the two keys that lead on. Faces stand one press Down, where each opens its person. */
@Composable
private fun PausedInfo(w: Item, cast: Boolean, at: Double, of: Double, speed: Float) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to G.artShade.copy(alpha = 0.92f), 0.35f to G.artShade.copy(alpha = 0.74f), 0.6f to G.artShade.copy(alpha = 0.38f), 0.82f to G.artShade.copy(alpha = 0.08f), 1f to G.artShade.copy(alpha = 0f))))
        Column(Modifier.align(Alignment.CenterStart).padding(start = G.contentX).width(560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            T("Paused", Type.label, color = G.onArtDim)
            TitleArt(w, maxWidth = 320.dp, height = 72.dp)
            if (w.isEpisode) T(listOfNotNull(w.episodeLabel, w.title).joinToString(" · "), Type.title, color = G.onArt, maxLines = 1)
            // A film's plot stays back while it is being watched, when the profile keeps plots hidden.
            val hide = LocalGraph.current.settings.hideFilmPlots && !w.isEpisode && !w.played
            (if (hide) w.tagline else w.overview)?.takeIf { it.isNotBlank() }?.let { T(it, Type.body, maxLines = 4, color = G.onArt) }
            // Where it stands, and when it would end if it went on now.
            if (of > 0) T(listOf("${clock(at)} of ${clock(of)}", ShowTimes.endsAt(app.aurora.tv.ui.theme.Today.time.toKotlinLocalTime(), of - at, speed)).joinToString(" · "), Type.label, color = G.onArtDim, maxLines = 1)
            Gap(h = 8.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.play, 14.dp, G.onArt); Gap(w = 8.dp); T("OK plays on", Type.label, color = G.onArt, maxLines = 1)
                if (cast) { Gap(w = 24.dp); Icon(Icons.chevronDown, 14.dp, G.onArt); Gap(w = 8.dp); T("Down shows who is in it", Type.label, color = G.onArt, maxLines = 1) }
            }
        }
    }
}

/** A chapter's own picture from the server, else the film's picture at that second, else the title's. */
@Composable
internal fun StopPicture(c: app.aurora.silo.Chapter, w: Item, tiles: TilePictures?) {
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
    "no_match" -> "Couldn’t match these to the audio. Use earlier or later instead."
    "failed" -> if (job.failure == "no_audio") "This file has no audio Silo can listen to." else "Silo couldn’t check this subtitle."
    else -> null
}

/**
 * Subtitle timing: Silo listens to the audio and lines the subtitle up, or the viewer moves it in
 * tenths of a second. The lines on the film move with every press, so the eye judges and not the number.
 * Back keeps what the eye settled on, and says so. Silo stores the fix for everyone who plays this file.
 */
@Composable
private fun SubtitleTimingPanel(
    fileId: String, key: String, track: SubtitleTrack?, base: Int? = null, onBase: (Int) -> Unit = {},
    /** Moves the lines on the film by this much more than the file it plays. False when they can only change once served again. */
    onShift: (Int) -> Boolean = { false },
    /** Left with a timing chosen and not saved: the file, its key, the new offset, the old one, the scale, the tag and whether the film shows it. */
    onLeft: (String, String, Int, Int, Double, String?, Boolean) -> Unit = { _, _, _, _, _, _, _ -> }, onChanged: (live: Boolean) -> Unit,
) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    var state by remember { mutableStateOf<app.aurora.silo.SubtitleSyncState?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** The delay being tried. Null until a step is pressed: then it starts from what Silo holds. */
    var draft by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(key) { state = runCatching { graph.catalog.subtitleSync(fileId, key) }.onFailure { note = friendly(it) }.getOrNull(); if (base == null) state?.timing?.let { onBase(it.offsetMs) } ?: onBase(0) }
    var live by remember { mutableStateOf(false) }
    /** What Silo holds and the film shows once this panel is left without a save. */
    var kept by remember { mutableStateOf<Int?>(null) }
    val from = base ?: 0
    LaunchedEffect(draft) { draft?.let { live = onShift(it - from) } }
    DisposableEffect(Unit) { onDispose { val was = kept ?: state?.timing?.offsetMs ?: from; draft?.takeIf { it != was }?.let { onLeft(fileId, key, it, was, state?.timing?.scale ?: 1.0, state?.etag, live) } } }
    fun save(to: Int) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val etag = state?.etag ?: runCatching { graph.catalog.subtitleSync(fileId, key).etag }.getOrNull()
                state = graph.catalog.setSubtitleTiming(fileId, key, to, state?.timing?.scale ?: 1.0, etag)
                val shown = onShift(to - from)
                kept = to; draft = null
                Toast.show("Subtitles: ${timingText(to).lowercase()}")
                onChanged(shown)
            } catch (c: CancellationException) { throw c } catch (e: Exception) {
                note = if (e is app.aurora.silo.SiloException && e.status == 412) "Someone changed this subtitle meanwhile. Try again." else friendly(e)
                state = runCatching { graph.catalog.subtitleSync(fileId, key) }.getOrNull()
            }
            busy = false
        }
    }
    // Low on the screen, so the lips stay in view while the words are moved.
    PlayerSheet {
        val saved = state?.timing?.offsetMs ?: 0
        val d = draft ?: saved
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.width(300.dp)) {
                T("Subtitle timing", Type.title)
                T(track?.let { subtitleName(it) } ?: if (state == null && note == null) "Loading…" else "This subtitle", Type.meta, maxLines = 1)
                Gap(h = 8.dp)
                T(SubtitleDelay.text(d), Type.headline, maxLines = 1)
                Gap(h = 4.dp)
                T(note ?: if (d != saved) (if (live) "On the film now. Back keeps it.\n" else "Back keeps it.\n") + "Before: ${SubtitleDelay.text(saved).lowercase()}." else "Words before the speech? Move them later. Words after it? Move them earlier.", Type.meta, color = G.inkDim, maxLines = 3)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleDelay.steps.forEachIndexed { i, by -> PillButton(SubtitleDelay.stepLabel(by), focusRequester = if (i == SubtitleDelay.steps.size / 2) fr else null, onClick = { draft = SubtitleDelay.step(d, by) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubtitleDelay.apply(saved, d)?.let { label -> PillButton(if (busy) "Saving…" else label, onClick = { save(d) }) }
                PillButton(if (busy && draft == null) "Listening to the audio…" else "Match to the audio", onClick = {
                    if (busy) return@PillButton
                    busy = true; note = null
                    scope.launch {
                        try {
                            var s = graph.catalog.startSubtitleSync(fileId, key)
                            var polls = 0
                            while (s.sync?.active == true && polls < 90) { delay(2_000); polls++; s = graph.catalog.subtitleSync(fileId, key) }
                            state = s
                            draft = null
                            note = syncOutcome(s.sync) ?: "Still working. Silo keeps going: check again in a minute."
                            if (s.sync?.status == "synced") { Toast.show("Subtitles matched to the audio"); onChanged(false) }
                        } catch (c: CancellationException) { throw c } catch (e: Exception) { note = friendly(e) }
                        busy = false
                    }
                })
                if (saved != 0 || d != 0) PillButton("Original timing", onClick = { if (saved == 0) draft = 0 else save(0) })
                }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
private fun FindSubtitlesPanel(fileId: String, w: Item, busy: Boolean, onFetch: (app.aurora.silo.SubtitleResult, (String) -> Unit) -> Unit, onLeave: () -> Unit) {
    val graph = LocalGraph.current
    val fr = remember { FocusRequester() }
    val device = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]?.language?.ifBlank { null } ?: "en"
    val languages = SubtitleLanguages.first(device, w.originalLanguage)
    val rest = remember(languages) { SubtitleLanguages.rest(languages) { langName(it) } }
    /** The long list, opened from "More languages". */
    var all by remember { mutableStateOf(false) }
    var lang by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<app.aurora.silo.SubtitleSearch?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lang) {
        val l = lang ?: return@LaunchedEffect
        results = null; error = null
        try { results = graph.catalog.searchSubtitles(fileId, listOf(l)) } catch (c: CancellationException) { throw c } catch (e: Exception) { error = friendly(e) }
    }
    // Back from the releases steps back to the languages, not out of the whole search.
    androidx.activity.compose.BackHandler(enabled = lang != null || all || busy) { if (busy) onLeave() else if (lang != null) lang = null else all = false }
    val other = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(G.artShade.copy(alpha = 0.9f))) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = G.contentX).width(720.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T("Find subtitles online", Type.title)
            Gap(h = 4.dp)
            T(if (busy) "Getting them now. Press Back to carry on watching: they come on when they are here." else if (lang == null) "Choose a language." else "Choose a release. The closest match to your file is first.", Type.meta)
            Gap(h = 8.dp)
            if (lang == null && all) {
                val names = androidx.compose.foundation.lazy.rememberLazyListState()
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 330.dp).fadeEdges(bottom = if (names.canScrollForward) 28.dp else 0.dp, list = names) { names.canScrollBackward }, state = names, verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                if (!busy) onFetch(res) { error = it }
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
    "Transcode" -> "That file didn’t play on this Fire TV, so your server is converting it."
    "Direct stream" -> "That file didn’t play on this Fire TV, so your server is repackaging it."
    else -> "That didn’t play, so your server found another copy."
}

/** The speed Auto plans from: the latest test, held under the profile's maximum bitrate. */
internal fun cappedKbps(measured: Int?, cap: Int?): Int? = when {
    cap == null -> measured
    measured == null -> cap
    else -> minOf(measured, cap)
}
