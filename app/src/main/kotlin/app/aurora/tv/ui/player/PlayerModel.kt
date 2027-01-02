package app.aurora.tv.ui.player

import androidx.compose.runtime.derivedStateOf
import app.aurora.tv.ui.components.focusSoon
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.key
import app.aurora.silo.versionToPlay
import app.aurora.tv.ui.components.Toast
import kotlinx.coroutines.flow.first
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.Channels
import app.aurora.silo.lounge.SpeedBook
import app.aurora.silo.lounge.LiveStats
import app.aurora.silo.lounge.NextUp
import app.aurora.silo.lounge.PictureFit
import app.aurora.silo.lounge.PreviousKey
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
import app.aurora.silo.QualityChange
import app.aurora.silo.StallWatch
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.theme.T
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import app.aurora.tv.Graph
import app.aurora.tv.ui.nav.Navigator

/**
 * All the player's page knows and does, away from how it is drawn. One of these lives as long as the page.
 *
 * It was once part of the page itself. The page then came to 19,454 code units in one method, and Android leaves a
 * method of more than 10,000 uncompiled: on a Fire TV every redraw of the player ran line by line. The parts of the
 * page read what they need from here, each small enough to compile. tools/big-methods.py keeps watch.
 */
@Stable
internal class PlayerModel(
    val initial: PlayRequest,
    val graph: Graph,
    val nav: Navigator,
    val context: android.content.Context,
    val scope: kotlinx.coroutines.CoroutineScope,
    /** Set when a session restarts while paused, so the new stream waits too. */
    // Saved with the page: an app taken down while the TV is off and built again on wake still comes back paused.
    paused: MutableState<Boolean>,
) {
    val settings = graph.settings
    val activity = context as? android.app.Activity
    var resumePaused by paused
    var req by mutableStateOf(initial)

    /** A value which belongs to one thing, a title or a stream, and is [first] again for the next. */
    class Kept<T>(private val of: () -> Any?, private val first: T) {
        private var held by mutableStateOf<Pair<Any?, T>?>(null)
        operator fun getValue(owner: Any?, p: kotlin.reflect.KProperty<*>): T { val h = held; return if (h != null && h.first == of()) h.second else first }
        operator fun setValue(owner: Any?, p: kotlin.reflect.KProperty<*>, value: T) { held = of() to value }
    }
    private fun <T> perTitle(first: T) = Kept({ req.contentId }, first)

    /** Bumped to reopen the same request, which an equal copy of req would not. */
    var reopen by mutableIntStateOf(0)
    /** Whether the stream on screen is a playlist, which reaches what it holds, or one long response, which reaches nothing on its own. */
    var hlsNow by mutableStateOf(false)
    /** How often this title was opened again because its stream starved. */
    var restarts by perTitle(0)
    /** Times a stalled stream was opened again since it last ran clean. */
    var reopens by perTitle(0)
    var jams by perTitle(0)
    /** Set once the server refused a lower quality for this title, so the stalled choice stops offering one. */
    var noLower by perTitle(false)
    var phase by mutableStateOf<Phase>(Phase.Loading)
    var engine by mutableStateOf<Engine?>(null)
    var session by mutableStateOf<PlaybackSession?>(null)
    var started by mutableStateOf<StartedPlayback?>(null)
    var watch by mutableStateOf<Item?>(null)
    var next by mutableStateOf<Item?>(null)
    var shuffle by mutableStateOf<app.aurora.silo.Shuffle?>(null)
    var trick by mutableStateOf<Trickplay?>(null)
    /** Skip marks from TheIntroDB for the title of this id, for the gaps in Silo's own. */
    var crowd by mutableStateOf<Pair<String, List<MarkerSegment>>?>(null)
    var subtitle by mutableStateOf<SubtitleTrack?>(null)
    var controls by mutableStateOf(false)
    /** The few seconds a film opens with: its name and its time line stand over the picture, and nothing takes focus. */
    var quiet by mutableStateOf(false)
    /** The curtain has gone, so the name may stand over the film. */
    var named by mutableStateOf(false)
    /** The engine whose first picture has reached the screen. Until it is the engine in use, the curtain hangs. */
    var shownOn by mutableStateOf<Engine?>(null)
    // The engine whose curtain has gone, fade and all: a Skip button waits for it, so it never stands on the curtain.
    var liftedOn by mutableStateOf<Engine?>(null)
    /** What is known of the title before its stream is: the picture for the curtain. */
    var early by mutableStateOf(knownNow(graph, nav, initial.contentId))
    // Which film [early] was read for. Between a press on another film and that reading, it still holds the one before.
    var earlyFor by mutableStateOf(initial.contentId)
    /** The page Play was pressed on, read before that page goes: the opening starts from its picture and its lettering. */
    val from = OpenedFrom.now(nav, early)
    /** The name's way: it stands where the page had it, goes to the middle, and once the film is there to the bar. */
    var onPage by mutableStateOf(from.name != null)
    val stage = NameStage()
    /** When the server was asked for the stream now opening, and how long ago that is. */
    var waited by mutableLongStateOf(0L)
    /** Ends the wait for an opening the viewer has given up on. */
    var letGo by mutableStateOf(kotlinx.coroutines.CompletableDeferred<Unit>())
    /** The look for the next episode failed. It is tried again quietly, and said at the end. */
    var nextLost by mutableStateOf(false)
    var nextTries by mutableIntStateOf(0)
    var looking by mutableStateOf(false)
    var panel by mutableStateOf(Panel.None)
    // The part of the Playback panel last looked at: the panel comes back on it.
    // The Playback sheet opens on the part used last, tonight or last week. The Sleep timer button opens it on the times themselves.
    var playbackPart by mutableStateOf(PlaybackPart.entries.firstOrNull { it.name == settings.playbackPart } ?: PlaybackPart.Speed)
    var sleepOnly by mutableStateOf(false)
    var lastInput by mutableLongStateOf(System.currentTimeMillis())
    var scrubSec by mutableStateOf<Double?>(null)
    var postPlayDismissed by mutableStateOf(false)
    /** The film is over and what follows waits for a press: the last frame stands with the card on it. */
    var lastFrame by mutableStateOf(false)
    var cardHeld by mutableStateOf(false)
    /** The viewer chose the credits, so nothing starts by itself after them. */
    var noCount by mutableStateOf(false)
    /** The value list open in the "How subtitles look" column of the sound and subtitle sheet. Back closes it first. */
    var lookList by mutableStateOf<String?>(null)
    /** The look of the subtitles is being chosen while none are on: a sample line stands on the film. */
    var lookSample by mutableStateOf(false)
    /** The range Silo's setting skipped a moment ago, while its Undo pill shows. */
    var skipUndo by mutableStateOf<MarkerSegment?>(null)
    /** Where a long jump left from, for the few seconds the way back is offered. A row of jumps keeps the first place. */
    var jumpedFrom by perTitle<Double?>(null)
    /** The jump came from the strip of chapters: Up opens that strip again, so the way back waits with the controls. */
    var jumpedInStrip by mutableStateOf(false)
    var jumpedAt by androidx.compose.runtime.mutableLongStateOf(0L)
    /** The focus is on a button which waits over the film. */
    var waitHeld by mutableStateOf(false)
    var fit by mutableStateOf(PictureFit.of(settings.pictureFit))
    var liveStats by mutableStateOf(settings.liveStats)
    var autoplays by mutableIntStateOf(0)
    val skipped = mutableStateMapOf<String, Boolean>()
    var subStyle by mutableStateOf<app.aurora.silo.SubtitleStyle?>(null)
    val styles = StyleKeeper(graph.scope, save = { graph.catalog.saveSubtitleStyle(it) }, show = { subStyle = it; engine?.applySubtitleStyle(it) }, failed = { Toast.show(StyleKeeper.LOST) })
    var subsOnline by mutableStateOf(false)
    var syncOn by mutableStateOf(false)
    var wantSubLanguage by mutableStateOf<String?>(null)
    var modeNote by mutableStateOf<String?>(null)
    /** The audio track picked here when the stream switched without a new session. */
    var audioPick by mutableStateOf<Int?>(null)
    /** The app's own sound decoder failed in this visit to the player: every stream after that is asked for without it. */
    var ownSoundBroken by mutableStateOf(false)
    fun deviceNow(): app.aurora.silo.DeviceProfile = graph.device.let { if (ownSoundBroken) it.withoutOwnSound() else it }
    // Tracks the viewer picked by hand. They carry to the next episode when it has a match,
    // so French audio or English SDH subtitles don't reset every 40 minutes.
    var carryAudio by mutableStateOf<app.aurora.silo.AudioTrack?>(null)
    var carrySub by mutableStateOf<SubtitleTrack?>(null)
    var carrySubSet by mutableStateOf(false)
    var pausedInfo by mutableStateOf(false)
    var dvNote by mutableStateOf<String?>(null)
    // Cinema touches.
    /** When the sleep timer stops playback, on the wall clock. Null is off. */
    var sleepAt by mutableStateOf<Long?>(null)
    /** The sleep timer's setting: minutes, -1 for the end of this film or episode, null for off. */
    var sleepChoice by mutableStateOf<Int?>(null)
    var sleepLeft by mutableStateOf<Long?>(null)
    /** Milliseconds left of an intermission. Null while the film runs. */
    var breakLeft by mutableStateOf<Long?>(null)
    var breakAsk by mutableStateOf(false)
    /** The film whose break was already offered: once a film. */
    var breakOffered by mutableStateOf<String?>(null)
    var stingerShown by mutableStateOf(false)
    /** The source second where subtitles shown for a jump back go off again. */
    var peekUntil by mutableStateOf<Double?>(null)
    var swapSaid by mutableStateOf<String?>(null)
    /** What Silo's timing of this subtitle was when the film got it. What is tried since then is a shift on top. */
    var timingBase by Kept<Int?>({ listOf(engine, subtitle?.trackId) }, null)
    /** A subtitle found online is on its way from its provider. */
    var fetching by mutableStateOf(false)
    /** A peek asked for while the jump goes through the server: shown once the new stream is open. */
    var peekWaiting by mutableStateOf<Pair<SubtitleTrack, Double>?>(null)
    val breakFocus = FocusRequester()
    /** OK is down on a clean screen. Let go quickly it pauses; held, the film runs at double speed. */
    var okDown by mutableStateOf(false)
    var okHeld by mutableStateOf(false)
    /** The speed to go back to when a held OK is let go. Null while nothing is held. */
    var heldFrom by mutableStateOf<Float?>(null)
    var lockTold by mutableStateOf(false)
    var channels by mutableStateOf(graph.lounge.channelsNow().orEmpty())
    /** True for a few seconds after a channel's film starts: what is on, and what follows. */
    var channelNote by mutableStateOf(false)

    fun tuneTo(ch: Channel?) {
        val r = ch?.let { graph.lounge.tuneIn(it) }
        when { r == null -> nav.back(); r == req -> reopen++; else -> req = r }
    }
    fun surf(up: Boolean) { channelId?.let { id -> Channels.neighbour(channels, id, up) }?.let { tuneTo(it) } }
    val playFocus = FocusRequester()
    val scrubFocus = FocusRequester()
    /** Where a jump through the server is heading while the stream opens again. More presses move it. */
    var seekingTo by perTitle<Double?>(null)
    /** The size of the jump button last pressed: OK pressed again while the stream opens repeats it. */
    var lastJump by mutableStateOf<Double?>(null)
    /** The control a jump through the server was pressed on. Focus returns to it when the film is back. */
    var refocus by mutableStateOf<FocusRequester?>(null)
    val skipFocus = FocusRequester()
    val offerFocus = FocusRequester()
    /** The chapters, or a sheet, were opened from the bare picture and close to that. */
    var overPicture by mutableStateOf(false)
    val skipUndoFocus = FocusRequester()
    val jumpFocus = FocusRequester()
    val nextFocus = FocusRequester()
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
    var recovering by mutableStateOf(false)
    val stalls = StallWatch { android.os.SystemClock.elapsedRealtime() }
    /** Milliseconds left on "Quality lowered to stop buffering · Restore quality". */
    var undoLeft by mutableStateOf<Long?>(null)
    /** Milliseconds left on "Playback keeps buffering · Lower quality · Keep quality". */
    var askLeft by mutableStateOf<Long?>(null)
    /** The viewer kept or restored the quality: no more lowering or asking for this title. */
    var answered by mutableStateOf<String?>(null)
    var cantLowerShown by mutableStateOf<String?>(null)
    var fixedSaid by mutableStateOf<String?>(null)
    var changing by mutableStateOf(false)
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
    // On the bare picture Skip intro has the focus, from the first second, and is the one button that ever takes OK unasked.
    // With the bar up it waits above the time line.
    val rootFocus = FocusRequester()

    /** The night it is and the hour, on the wall clock, as the Lounge keeps it: one question a night at bedtime. */
    private fun tonight(): Pair<Long, Int> {
        val at = java.time.Instant.ofEpochSecond(graph.lounge.clock()).atZone(java.time.ZoneId.systemDefault())
        return StillWatching.nightOf(at.toLocalDate().toEpochDay(), at.hour) to at.hour
    }
    /** True when the next one would not start by itself: the page asks "Still watching?" first. */
    private fun asksFirst(): Boolean {
        val (night, hour) = tonight()
        return StillWatching.ask(autoplays, System.currentTimeMillis() - lastInput, settings.stillWatchingHours, settings.stillWatchingEpisodes, settings.stillWatchingBedtime, hour, graph.lounge.askedNight == night)
    }
    fun playNext(auto: Boolean) {
        val n = next ?: return
        // A sleep timer set to the end of this episode stops here.
        if (auto && sleepChoice == -1) { nav.back(); return }
        if (auto && asksFirst()) {
            val (night, hour) = tonight()
            if (StillWatching.inNight(settings.stillWatchingBedtime, hour)) graph.lounge.askedNight = night
            engine?.pause(); phase = Phase.StillWatching; return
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

    fun setSleep(minutes: Int?) {
        sleepChoice = minutes
        sleepAt = minutes?.takeIf { it > 0 }?.let { System.currentTimeMillis() + it * 60_000L }
        Toast.show(when (minutes) { null -> "Sleep timer off"; -1 -> "Playback stops when this ${if (watch?.isEpisode == true) "episode" else "film"} ends"; else -> "Playback stops in $minutes minutes" })
    }

    // ---------------------------------------------------------------- what follows from the state
    val profile get() = graph.store.profile
    val incognito get() = req.incognito
    // A Lounge channel: the film on air, joined where the schedule has reached.
    val channelId get() = req.channelId
    val channel get() = channels.firstOrNull { it.id == channelId }
    /** The file which plays. */
    val version get() = started?.playing
    // Position changes four times a second. It is read only where it is drawn (the scrubber) or through
    // derived flags that change a few times a film, so the player doesn't recompose with the clock.
    val pos: () -> Double = { val ee = engine; if (ee != null) ee.positionMs / 1000.0 + offset() else 0.0 }
    val dur: Double get() = if (watch != null) srcDuration() else 0.0
    // Every marked range in source order. Silo can mark a cold-open recap, two intros or a mid-credits scene;
    // older servers send one range of each kind.
    val segments: List<MarkerSegment> by derivedStateOf { app.aurora.silo.titles.CrowdRules.fill(siloSegments, version?.credits ?: watch?.credits, crowd?.takeIf { it.first == watch?.id }?.second.orEmpty()) }
    internal val siloSegments: List<MarkerSegment> by derivedStateOf {
        version?.markerSegments?.filter { it.end > it.start }?.takeIf { it.isNotEmpty() } ?: run {
            val intro = version?.intro ?: watch?.intro
            val recap = version?.recap ?: watch?.recap
            listOfNotNull(recap?.let { MarkerSegment("recap", it.start, it.end) }, intro?.let { MarkerSegment("intro", it.start, it.end) })
        }
    }
    // The last credits range is the end credits: the next-episode card handles it. Earlier ones get a Skip button.
    private val endCredits get() = segments.lastOrNull { it.kind == "credits" }
    val credits: TimeRange? get() = endCredits?.let { TimeRange(it.start, it.end) } ?: version?.credits ?: watch?.credits

    val skip: Pair<MarkerSegment, String>? by derivedStateOf {
        val introMode = graph.features.introSkipMode
        val p = pos()
        // Nothing to skip while the curtain hangs: the button comes with the picture.
        if (liftedOn !== engine) null else segments.firstOrNull { m -> p >= m.start && p < m.end - 2 && m !== endCredits && !(m.kind == "intro" && introMode == "never") && !(m.kind == "recap" && settings.skipRecap == "never") && !(m.kind == "credits" && settings.skipCredits == "never") }
            ?.let { m -> m to skipLabel(m.kind) }
    }
    val chapters by derivedStateOf { (version ?: watch?.versions?.firstOrNull())?.chapters.orEmpty().filter { it.end > it.start } }
    // What Up opens: the chapters, or even steps through a film whose file has none.
    val stops by derivedStateOf { Stops.of(chapters, dur) }
    /** The small pictures of the time line and the chapters. */
    val tiles by derivedStateOf { trick?.let { t -> TilePictures(context.applicationContext, t) { graph.catalog.imageUrl(it) } } }
    /** One key told as the film starts. */
    var tip by mutableStateOf<KeyTip?>(null)
    /** The line on what Down brings, for the first few films only. */
    val hint = MoreHint.due(context)
    // With "keep credits" the next-episode card waits for the last seconds, so post-credit scenes play out.
    // Without a marker, Silo's "Next Up opens" setting decides: 30 seconds unless the profile changed it.
    val inCredits by derivedStateOf { NextUp.open(pos(), dur, credits?.start, graph.features.nextPromptSeconds, settings.keepCredits) }
    val postPlay get() = next != null && phase == Phase.Playing && (lastFrame || (inCredits && !postPlayDismissed))
    val isFilm get() = watch?.isEpisode == false
    /** The curtain hangs until this stream's own first picture is there. */
    val curtain get() = phase == Phase.Loading || (phase == Phase.Playing && shownOn !== engine)
    val stinger by derivedStateOf { watch?.takeIf { !it.isEpisode }?.let { Stinger.of(it) } ?: Stinger.None }
    val stingerNote get() = stinger.note?.takeIf { settings.stingerNotes }
    // A film's credits: from Silo's marker, else its last four minutes.
    val atCredits by derivedStateOf { dur > 0 && pos() >= (credits?.start ?: maxOf(dur - 240, dur * 0.9)) }
    /** Where the film end page shows: a film that is no channel, shuffle or kids' sleep stop. */
    val filmEndPage get() = isFilm && channelId == null && req.shuffleId == null && next == null && settings.filmEndPage && sleepChoice != -1 && !incognito && !settings.simpleMode
    /** Where the series end page shows: the last episode on the server, played to its end in the usual way. */
    val seriesEndPage get() = watch?.isEpisode == true && channelId == null && req.shuffleId == null && next == null && settings.filmEndPage && sleepChoice != -1 && !incognito && !settings.simpleMode
    val takesOk get() = skip?.first?.kind == "intro" && jumpedFrom == null
    /** The button standing over the film which nobody asked for, and which waits one press Up away: OK goes on meaning pause. */
    val waits: FocusRequester? get() = when {
        jumpedFrom != null && (controls || !jumpedInStrip) -> jumpFocus
        skip != null -> skipFocus.takeIf { controls || !takesOk }
        skipUndo != null -> skipUndoFocus
        breakAsk -> breakFocus
        undoLeft != null || askLeft != null -> offerFocus
        else -> null
    }
    // Down from the buttons: this title's people, and what else is part-watched. Kids mode and Simple mode leave the people out: a person is a page, and a page leads on.
    // An episode listed without its people borrows the series' own.
    val castShut get() = graph.kids || settings.simpleMode
    var seriesCast by Kept<List<app.aurora.silo.CastMember>>({ watch?.seriesId }, emptyList())
    val moreCast by derivedStateOf { if (castShut) emptyList() else watch?.cast.orEmpty().filter { it.personId != null }.ifEmpty { seriesCast.filter { it.personId != null } }.take(12) }
    private var others: Pair<Any?, List<Item>>? = null
    /** What else is part-watched, as Home had it when this title came: the row does not change under the viewer. */
    val moreItems: List<Item> get() {
        val w = watch
        val key = w?.id to channelId
        others?.let { (k, list) -> if (k == key) return list }
        val list = if (channelId != null || w == null) emptyList()
        else androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { graph.memoryHome().orEmpty() }.filter { it.isResumeRow || it.isNextUpRow }.flatMap { it.items }
            .distinctBy { it.seriesId ?: it.id }.filter { it.id != w.id && (it.seriesId == null || it.seriesId != w.seriesId) }.take(12)
        others = key to list
        return list
    }
    val hasTracks get() = (started?.playing?.audioTracks?.size ?: 0) > 1 || started?.plan?.subtitle?.inventory?.isNotEmpty() == true || subsOnline || graph.demo

    // ---------------------------------------------------------------- the ask for a stream
    /** The choices a stream is asked for with. A stream opened ahead is used only while all of them still hold. */
    internal data class Wanted(val req: PlayRequest, val with: List<Any?>)
    private fun wanting(r: PlayRequest) = Wanted(r, listOf(profile?.id, carryAudio, carrySubSet, carrySub?.trackId, ownSoundBroken, settings.ownSound, settings.versionDefault, settings.thinLine,
        graph.features.preferredQuality, graph.features.maxBitrateKbps, graph.device.capabilities.audioPassthrough))
    /** A stream Silo has opened, and what it was asked for. */
    internal class Opened(val session: PlaybackSession, val started: StartedPlayback, val asked: PlayRequest, val profile: app.aurora.silo.Profile)
    /** Lives on after the page: a stream still opening when the page goes has to be closed. */
    private val ahead = app.aurora.silo.lounge.Ahead<Wanted, Opened>(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)) { r ->
        graph.streams.close { r.session.stop(r.started.playerStartSeconds, true) }
        Trace.say("ahead: the next stream was not needed and is given back")
    }
    fun dropAhead() = ahead.drop()

    /** True while the card counts down to an episode which starts by itself, from its beginning, on a stream of its own. */
    val aheadDue: Boolean get() = postPlay && !noCount && sleepChoice != -1 && !graph.demo && channelId == null && req.shuffleId == null &&
        next?.let { it.isEpisode && app.aurora.silo.lounge.Ahead.fresh(it.resumeSeconds) } == true && AutoNext.seconds(settings, graph.features) > 0 &&
        // A server which makes the stream has its hands full with one.
        started?.let(::ownFile) == true

    /** Opens the next episode beside the end of this one, for as long as the card counts. */
    suspend fun openAhead() {
        val n = next ?: return
        val e = engine ?: return
        while (e.waiting || !app.aurora.silo.lounge.Ahead.calm(e.bufferedAheadMs, ((srcDuration() - srcPos()) * 1000).toLong())) delay(250)
        if (asksFirst()) return
        // The account's streams are few. With another screen playing, the second one is not for this.
        val playing = graph.catalog.activeStreams().size
        if (playing > 1) { Trace.say("ahead: $playing streams run on the account, so the next one waits its turn"); return }
        val r = PlayRequest(n.id, incognito = incognito)
        ahead.open(wanting(r)) {
            val from = System.currentTimeMillis()
            val o = open(r, quietly = true) ?: return@open null
            Trace.say("ahead: Silo opened the next stream in ${System.currentTimeMillis() - from} ms, delivery=${o.started.plan.delivery}")
            // The index is read beside it. Who presses Play now does not wait for the end of that.
            val key = if (ownFile(o.started) && !r.leavesNoTrace) app.aurora.silo.lounge.CueTrim.key(graph.store.server, o.started.playing) else null
            if (key != null) graph.scope.launch {
                val there = app.aurora.stream.WarmIndex(context.applicationContext, app.aurora.stream.IndexShelf.of(context), androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(graph.http), Trace::say)
                    .read(android.net.Uri.parse(o.started.url), key)
                Trace.say("ahead: the index of the next one is ${if (there) "here" else "not here"} after ${System.currentTimeMillis() - from} ms")
            }
            o
        }
        delay(app.aurora.silo.lounge.Ahead.KEEP_MS)
        ahead.drop()
    }

    /**
     * Asks Silo for the stream of [here]. Null when the viewer has jumped on since. [quietly]: ahead of time, with a film
     * on screen, so nothing of the page changes and no question is asked.
     */
    private suspend fun open(here: PlayRequest, quietly: Boolean = false): Opened? {
        val p = profile ?: throw IllegalStateException("Pick a profile first.")
        val feat = graph.features
        // Silo's Preferred quality and Maximum bitrate, as the profile set them in Settings or on the web.
        val asProfile = p.copy(qualityPreference = feat.preferredQuality.takeIf { it != "auto" } ?: p.qualityPreference)
        // Resume a few seconds early, as the profile asks.
        val wantAudio = carryAudio?.takeIf { here.audioTrackIndex == null }
        val preAt = System.currentTimeMillis()
        // Read here and handed on, so the curtain has its picture and its name while the server gets the stream ready.
        val pre = try { graph.catalog.watch(here.contentId) } catch (c: CancellationException) { throw c } catch (e: Exception) { null }
        if (pre != null && !quietly) early = pre
        if (pre != null) Trace.say("opening: title details in ${System.currentTimeMillis() - preAt} ms")
        // The best file needs more than the line brings, and a lighter one stands beside it. Asked once, on a film the
        // viewer has started: an episode which follows by itself has nobody to ask, and takes the lighter one.
        val thin = pre?.takeIf { here.fileId == null }?.let { i -> ThinLine.of(i, graph.device, asProfile.qualityPreference, settings.versionDefault, graph.lineKbps()) }
        if (thin != null && settings.thinLine == app.aurora.silo.lounge.VersionPick.ASK && !graph.kids && channelId == null && here.contentId == initial.contentId && !resumePaused && !quietly) {
            val answer = kotlinx.coroutines.CompletableDeferred<String>()
            Trace.say("version: asking, the line brings ${thin.lineKbps} kbps and the best file needs ${thin.bestKbps}")
            phase = Phase.Thin(thin, answer)
            settings.thinLine = answer.await()
            phase = Phase.Loading
        }
        val line = if (thin != null && settings.thinLine != app.aurora.silo.lounge.VersionPick.ANYWAY) thin.lineKbps else null
        if (thin != null) Trace.say("version: the line brings ${thin.lineKbps} kbps, the best file needs ${thin.bestKbps}: ${if (line != null) "a lighter one plays" else "it plays anyway"}")
        var s = PlaybackSession(graph.catalog, graph.playback, deviceNow(), asProfile, settings.versionDefault, line) { cappedKbps(graph.recentKbps(), feat.maxBitrateKbps) }
        val resumeAt = pre?.takeIf { here.startAt == null && settings.resumeRewind > 0 && it.resumeSeconds > settings.resumeRewind }?.let { it.resumeSeconds - settings.resumeRewind }
        val carriedAudio = wantAudio?.let { a -> pre?.versionToPlay(here.fileId, graph.device, asProfile.qualityPreference, settings.versionDefault, line)?.audioTracks?.let { list -> matchAudio(list, a) } }
        val asking = if (carriedAudio != null) here.copy(audioTrackIndex = carriedAudio) else here
        val first = if (resumeAt != null) asking.copy(startAt = resumeAt) else asking
        // One stream from this app at a time: this opening waits for the one before it and for the stream being closed.
        // Let the start finish even if the viewer backs out, so the session it opens is stopped, not left open.
        val asked = System.currentTimeMillis()
        val free = if (quietly) kotlinx.coroutines.CompletableDeferred() else letGo
        suspend fun ask(with: PlaybackSession) = graph.streams.open {
            with.say = Trace::say
            // Time spent before this line went to the title's details and to the stream before this one closing.
            Trace.say("opening: ${System.currentTimeMillis() - asked} ms waiting for the stream before")
            val answer = graph.scope.async { runCatching { with.start(first, pre) } }
            try {
                // A viewer who gives up on a long wait frees the way at once. What the server still opens is closed when it comes.
                withContext(NonCancellable) {
                    kotlinx.coroutines.selects.select<Result<StartedPlayback>> {
                        answer.onAwait { it }
                        free.onAwait { Result.failure(CancellationException("the viewer gave up on this opening")) }
                    }
                }.getOrThrow()
            } finally {
                if (!answer.isCompleted) graph.streams.close { answer.await(); if (with.isStarted) with.stop(with.started.playerStartSeconds, true) }
                else if (!currentCoroutineContext().isActive && with.isStarted) graph.streams.close { with.stop(with.started.playerStartSeconds, true) }
            }
        }
        val st = try { ask(s) } catch (e: PlaybackUnavailable) {
            // Silo says the same ask could pass in a moment: a stream just closed still in its count, or a busy
            // moment at the start. One quiet second try, then the viewer is told.
            // Opened ahead there is no hurry and nobody waits: the usual opening comes in some seconds.
            if (!e.retryable || quietly) throw e
            Trace.say("start refused (${e.reason}), one more try in ${StartRefusal.WAIT_MS} ms")
            delay(StartRefusal.WAIT_MS)
            s = PlaybackSession(graph.catalog, graph.playback, deviceNow(), asProfile, settings.versionDefault, line) { cappedKbps(graph.recentKbps(), feat.maxBitrateKbps) }
            ask(s)
        }
        currentCoroutineContext().ensureActive()
        // More presses came while this stream opened and the jump has moved on: this stream is not the
        // one wanted. It is closed here and the next opening, at the place the presses reached, waits for that.
        val heading = seekingTo
        if (!quietly && heading != null && here.startAt != null && heading != here.startAt) {
            Trace.say("the jump moved on to ${heading.toInt()} s while ${here.startAt?.toInt()} s opened: closing this one")
            graph.streams.close { s.stop(st.playerStartSeconds, true) }
            return null
        }
        return Opened(s, st, asking, p)
    }

    /** The subtitle a stream opens with, and what to say when nobody chose it. */
    private class SubtitlePick(val track: SubtitleTrack?, val said: String? = null)
    private fun subtitleFor(st: StartedPlayback, ask: PlayRequest, p: app.aurora.silo.Profile): SubtitlePick {
        val inv = st.plan.subtitle?.inventory.orEmpty()
        val chosen = st.plan.subtitle?.takeIf { it.mode != "off" && it.mode != "burn_in" }?.trackId?.let { id -> inv.firstOrNull { it.trackId == id } }
        // A subtitle just fetched from a provider: pick the newest track in its language.
        val fetched = wantSubLanguage?.let { lang -> inv.lastOrNull { it.language?.startsWith(lang.take(2), ignoreCase = true) == true } }
        val carried = if (carrySubSet && req.subtitleTrackIndex == null) carrySub?.let { c -> matchSubtitle(inv, c) } else null
        val pick = when {
            req.subtitleTrackIndex == -1 -> null
            fetched != null -> fetched
            carrySubSet && req.subtitleTrackIndex == null && carrySub == null -> null // Off stays off
            carried != null -> carried
            else -> chosen ?: subtitle?.let { old -> inv.firstOrNull { it.trackId == old.trackId } }
        }
        // Sound in another language and no subtitles chosen: show them in the profile's language.
        // Off picked by hand, for this title or earlier in the series, stays off.
        if (pick == null && settings.subsForForeignAudio && req.subtitleTrackIndex != -1 && !carrySubSet && !settings.subsKeptOff(st.watch.seriesId ?: st.watch.id)) {
            val tracks = st.playing.audioTracks
            val playing = tracks.getOrNull(ask.audioTrackIndex ?: st.plan.selectedTracks?.audio?.index ?: st.playing.effectiveAudioTrackIndex ?: -1) ?: tracks.firstOrNull { it.default } ?: tracks.firstOrNull()
            val mine = p.subtitleLanguage.takeIf { it.isNotBlank() } ?: "en"
            SubtitleRules.forForeignAudio(playing?.language, mine, inv)?.let { t ->
                return SubtitlePick(t, "Subtitles on: the sound is in ${app.aurora.tv.ui.screens.languageName(SubtitleRules.code(playing?.language) ?: "")}")
            }
        }
        return SubtitlePick(pick)
    }

    // ---------------------------------------------------------------- start or restart
    /** Opens [req]: the stream before it is closed, the server asked, the player built. */
    suspend fun start() {
        // Taken before anything else happens. What was opened ahead for another episode, or with other choices, is given back.
        val coming = ahead.claim(wanting(req))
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
                val ready = coming?.let { ahead.await(it) }
                val o = ready ?: open(req) ?: return
                val st = o.started
                val s = o.session
                val ask = o.asked
                val p = o.profile
                if (ready != null) { s.pressed(); early = st.watch; Trace.say("opening: this stream was opened during the credits before it") }
                session = s; started = st; watch = st.watch; audioPick = null
                val inv = st.plan.subtitle?.inventory.orEmpty()
                val sidecars = inv.filter { it.delivery == "sidecar" && it.url != null }.map { it to graph.playback.streamUrl(it.url!!) }
                val embedded = inv.filter { it.delivery == "embedded" }
                val pick = subtitleFor(st, ask, p)
                wantSubLanguage = null
                subtitle = pick.track
                pick.said?.let { Toast.show(it) }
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
            startTitleData(w)
        } catch (c: CancellationException) { throw c } catch (e: Exception) {
            // The account's limit of videos at once: say what is playing, so the household knows which one to stop.
            Trace.say("error: the start failed before a stream opened: ${e.javaClass.simpleName}" + ((e as? app.aurora.silo.SiloException)?.let { " http ${it.status}" } ?: ""))
            phase = Phase.Failed(if (e is PlaybackUnavailable && e.reason == StartRefusal.LIMIT) StartRefusal.atLimit(e.message, graph.catalog.activeStreams()) else friendly(e),
                signIn = (e as? app.aurora.silo.SiloException)?.isAuth == true,
                away = (e as? app.aurora.silo.SiloException)?.isOffline == true || (e is java.io.IOException && e !is app.aurora.silo.SiloException))
        }
    }

    // ---------------------------------------------------------------- clocks
    /** Runs as long as [e] is the player in use: its place, its health, the reports to the server. */
    suspend fun watchOver(e: Engine) {
        var lastReport = System.currentTimeMillis()
        var lastTick = lastReport
        var seeks = e.seeks
        var jumpedAt: Long? = null
        var calmFrom = 0L
        var pausedFrom = 0L
        while (currentCoroutineContext().isActive) {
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
}
