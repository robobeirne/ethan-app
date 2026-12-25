@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.tv.ui.player

import app.aurora.tv.Brand
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaSession
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.factory.AssRenderersFactory
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import java.util.UUID
import app.aurora.silo.SubtitleForm
import app.aurora.silo.SubtitleStyle
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.lounge.PictureFit
import app.aurora.tv.ui.components.Art
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * What the player screen drives. The real engine wraps Media3; the demo
 * engine runs a clock over artwork, so every control works without a server.
 */
/**
 * Holds back a play which comes from outside the app (the media session: Alexa, HDMI-CEC, the system) for a short time
 * after the app comes back from a long time away. The viewer's own keys go straight to the player and are never held.
 */
object PlayGate {
    const val HOLD_MS = 10_000L
    @Volatile private var until = 0L
    /** Starts the hold at [now]. */
    fun hold(now: Long = android.os.SystemClock.elapsedRealtime()) { until = now + HOLD_MS }
    /** Ends the hold: the viewer pressed a key. */
    fun open() { until = 0L }
    /** True when a play from outside may go ahead at [now]. A refusal is written to the log. */
    fun lets(what: String, now: Long = android.os.SystemClock.elapsedRealtime()): Boolean {
        if (now >= until) return true
        Trace.say("media session: $what from outside the app held back, ${until - now} ms after the app came back")
        return false
    }
}

interface Engine {
    val positionMs: Long
    val durationMs: Long
    val playing: Boolean
    val buffering: Boolean
    val ended: Boolean
    val error: String?
    /**
     * What failed, for Silo's failure recovery: decoder_error, container_error, audio_renderer_error or
     * stream_http_error. Null for a dropped connection, which a fresh attempt at the same spot fixes.
     */
    val errorKind: String? get() = null
    /** True when the error came from the app's own sound decoder. Silo then plans the next route without it. */
    val ownSoundFailed: Boolean get() = false
    /** The track the player gave up on, where it says which. */
    val errorFormat: androidx.media3.common.Format? get() = null
    val speed: Float
    /**
     * True while the sound leaves as a surround bitstream for the receiver to decode. Sound in
     * that form can't be sped up or slowed down, so the speed stays at 1 until a decoded track plays.
     */
    val speedLocked: Boolean get() = false

    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun changeSpeed(s: Float)
    /** Shows a subtitle the stream carries. False when the stream lacks it and the server must add it. */
    /** [peek]: shown for a jump back with subtitles off. It starts no heavy work on the server and says nothing when late. */
    fun showSubtitle(track: SubtitleTrack?, peek: Boolean = false): Boolean
    fun release()

    /** Pulls position from the engine into observable state. Called on a short timer. */
    fun tick()

    /** What to say about the chosen subtitle file, or null: still on its way, empty, not loaded. */
    val subtitleNote: String? get() = null

    /** Text subtitles drawn in the profile's style from Silo. */
    fun applySubtitleStyle(style: SubtitleStyle) {}
    /** Raises subtitles above the controls while they show, so a line is never hidden behind the timeline. */
    fun liftSubtitles(covered: Float) {}
    /** Shows the chosen subtitle [ms] later than its file says, at once. False when this kind of subtitle can't move until it is served again. */
    fun shiftSubtitles(ms: Int): Boolean = false
    /** The video's frame rate and size once known, for matching the TV's display mode. */
    val videoFrameRate: Float? get() = null
    val videoHeight: Int? get() = null
    /** Codecs, decoders and dropped frames, for the info overlay. */
    val stats: StreamStats get() = StreamStats()
    /** Selects audio track [index] of [count] without a new session. False when the stream lacks it. */
    fun showAudio(index: Int, count: Int): Boolean = false
    /** Night mode: compresses loud peaks and lifts speech. False when the device cannot. */
    fun setNightMode(on: Boolean): Boolean = false
    val nightMode: Boolean get() = false
    /** How far speech is raised over the rest of the sound: 0 as mixed, 1 clearer, 2 louder still. */
    val voices: Int get() = 0
    /** False when the device cannot, or when the receiver decodes this sound. */
    fun setVoices(level: Int): Boolean = false

    // ---- For the buffering watch ----
    /** The player wants to play and has run out of data. */
    val waiting: Boolean get() = false
    /** Media held past the playhead. */
    val bufferedAheadMs: Long get() = 0
    /** Since the last media byte arrived, or null before any did. */
    val msSinceLastByte: Long? get() = null
    /** Throughput of this stream while bytes flowed, or null without a reading of a second or more. */
    val throughputKbps: Int? get() = null
    /** Goes up on every seek, the remote's and Alexa's included. */
    val seeks: Int get() = 0
    /** Why the film paused when nobody pressed Pause, in words for the screen. Null once it plays again. */
    val halted: String? get() = null
    /** True while the viewer wants the film to run, playing or still waiting for data. False only for a pause. */
    val wantsPlay: Boolean get() = playing
    /** How long the film has stood still while it should run. It counts the picture, not the player's state, which can flip many times a second. */
    val stuckMs: Long get() = 0
    /** True when the buffer holds all the memory allows. With [stuckMs] it means the stream itself is starved. */
    val full: Boolean get() = false
    /** True once this stream has shown a picture. A wait before that is the server getting ready, not a stall. */
    val begun: Boolean get() = false
    /** How long the player's own thread has given no sign of life. Zero while it answers. See [app.aurora.silo.lounge.PlayerThread]. */
    val threadSilentMs: Long get() = 0
    /**
     * Opens the stream again at the current position on a fresh connection, keeping the session.
     * False when the stream cannot be read from the middle: the caller then asks the server for a new one.
     */
    fun reconnect(): Boolean = false
    /** True while the player itself says it is playing: wanted, ready, and not held back by the system. */
    val ready: Boolean get() = false
    /**
     * Starts the player again in place after a jam, see [app.aurora.silo.lounge.Jam]. A jam right after a jump
     * makes later jumps in this stream start the player again too. False when the stream cannot be read from the middle.
     */
    fun unjam(): Boolean = false

    /** How the picture sits on the TV. */
    fun setFit(fit: PictureFit) {}

    @Composable
    fun Surface(modifier: Modifier)
}

/** What an engine knows about the stream, for the info overlay. */
data class StreamStats(
    val video: String? = null,
    val videoDecoder: String? = null,
    val audio: String? = null,
    val audioDecoder: String? = null,
    val droppedFrames: Int = 0,
    /** Channels of the sound which reaches the device. Null until the stream says. */
    val audioChannels: Int? = null,
)

class ExoEngine(
    context: Context,
    private val http: OkHttpClient,
    url: String,
    hls: Boolean,
    private val sidecars: List<Pair<SubtitleTrack, String>>,
    startMs: Long,
    initialSubtitle: SubtitleTrack?,
    /** Subtitle tracks the stream itself carries, in file order. */
    private val embedded: List<SubtitleTrack> = emptyList(),
    /** Set when Dolby Vision must play through the HEVC decoder on this device. */
    avoidDolbyVision: Boolean = false,
    /** The bitrate of the stream, which sizes the buffer in seconds. */
    needKbps: Int? = null,
    /** False for one long response with no index, which can only be read from its first byte. */
    private val seekable: Boolean = true,
    /** Where this stream starts in the film. A subtitle file is timed against the film, not against the stream. */
    private val offsetMs: Long = 0,
    /** The sound track the plan names, counted in the file. Set only when the stream is the file itself. */
    initialAudio: Int? = null,
    /** How many sound tracks the file has. */
    private val audioCount: Int = 0,
    /** True to let the app's own decoder play sound this device has no decoder for. See [OwnDecoder]. */
    ownSound: Boolean = false,
) : Engine {
    private val player: ExoPlayer
    private val ass: AssHandler? = if (AssSupport.available) runCatching { AssHandler(AssRenderType.OVERLAY_OPEN_GL) }.getOrNull() else null
    private val session: MediaSession?
    private var night: DynamicsProcessing? = null
    /**
     * Styled ASS files go through the player, which draws them with libass. Every other subtitle file is fetched
     * and drawn by the app ([SidecarText]), so that no film waits for a subtitle.
     */
    private val piped = if (ass != null) sidecars.filter { (t, u) -> SubtitleForm.of(t.codec, u) == SubtitleForm.Ssa } else emptyList()
    private val drawn = sidecars - piped.toSet()
    private val sidecarIds = piped.map { it.first.trackId }.toSet()
    override var subtitleNote by mutableStateOf<String?>(null); private set

    override var positionMs by mutableLongStateOf(startMs); private set
    override var durationMs by mutableLongStateOf(0L); private set
    override var playing by mutableStateOf(false); private set
    override var buffering by mutableStateOf(true); private set
    override var ended by mutableStateOf(false); private set
    override var error by mutableStateOf<String?>(null); private set
    override var errorKind: String? = null; private set
    override var ownSoundFailed: Boolean = false; private set
    /** The track the player gave up on, where it says which. */
    @Volatile override var errorFormat: androidx.media3.common.Format? = null; private set
    override var speed by mutableFloatStateOf(1f); private set
    override var speedLocked by mutableStateOf(false); private set
    override var videoFrameRate by mutableStateOf<Float?>(null); private set
    override var videoHeight by mutableStateOf<Int?>(null); private set
    override var stats by mutableStateOf(StreamStats()); private set
    override var nightMode by mutableStateOf(false); private set
    override var voices by mutableIntStateOf(0); private set
    private var style = SubtitleStyle()
    private var view: PlayerView? = null
    /** A subtitle asked for before the stream listed its tracks. */
    private var pendingSubtitle: SubtitleTrack? = null
    private var pendingAudio: Int? = initialAudio
    private var decoderAt = 0L
    private val meter = LinkMeter()
    override var wantsPlay by mutableStateOf(true); private set
    private var movedAt = android.os.SystemClock.elapsedRealtime()
    private var movedPos = startMs
    private var stuckSaid = 0L
    private fun running() = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playbackState != Player.STATE_IDLE
    override val stuckMs: Long get() = if (running()) android.os.SystemClock.elapsedRealtime() - movedAt else 0
    override val waiting: Boolean get() = running() && (player.playbackState == Player.STATE_BUFFERING || stuckMs >= Stuck.AFTER_MS)
    private val allocator = androidx.media3.exoplayer.upstream.DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
    private val capBytes = BufferBudget.cap(Runtime.getRuntime().maxMemory())
    override val full: Boolean get() = allocator.totalBytesAllocated >= capBytes * 9 / 10
    override var begun by mutableStateOf(false); private set
    // A sign of life from the player's own thread, asked for on every tick. See PlayerThread.
    private var pulse: android.os.Handler? = null
    @Volatile private var askedAt = 0L
    private var placeSaid = false
    private val alive = Runnable { askedAt = 0L }
    override val threadSilentMs: Long get() = askedAt.let { if (it == 0L) 0 else android.os.SystemClock.elapsedRealtime() - it }
    private fun feelPulse() {
        val h = pulse ?: return
        val silent = threadSilentMs
        if (askedAt == 0L) { askedAt = android.os.SystemClock.elapsedRealtime(); placeSaid = false; h.post(alive) }
        else if (silent >= app.aurora.silo.lounge.PlayerThread.SLOW_MS && !placeSaid) {
            placeSaid = true
            Trace.say("player thread silent $silent ms: state=${player.playbackState} ahead=${player.totalBufferedDuration} ms held=${allocator.totalBytesAllocated shr 20} MB")
            PlayerHealth.places(h.looper.thread).forEach { Trace.say(it) }
        }
    }
    override val ready: Boolean get() = running() && player.playbackState == Player.STATE_READY &&
        player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
    private var jumpedAt = 0L
    private var jumpsRestart = false
    private var outputAt = 0L
    private var drySaid = 0L
    override fun unjam(): Boolean {
        val since = jumpedAt.takeIf { it != 0L }?.let { android.os.SystemClock.elapsedRealtime() - it }
        if (!reconnect()) return false
        if (!jumpsRestart && app.aurora.silo.lounge.Jam.fromJump(since)) {
            jumpsRestart = true
            Trace.say("jump: the jam came $since ms after a jump. Further jumps in this stream start the player again")
        }
        return true
    }
    override fun reconnect(): Boolean {
        if (!seekable) return false
        val at = player.currentPosition
        Trace.say("reconnect at ${at / 1000} s")
        // Stop drops the stalled connection and keeps the place. Prepare reads again from there.
        player.stop()
        player.seekTo(at)
        player.prepare()
        movedAt = android.os.SystemClock.elapsedRealtime(); movedPos = at
        return true
    }
    /**
     * Reads the player and settles what the screen shows. A starved stream flips between buffering and ready many
     * times a second: while the picture stands still the film counts as waiting, whatever the state says that instant.
     */
    private fun mark() {
        val now = android.os.SystemClock.elapsedRealtime()
        val p = player.currentPosition
        if (!running() || p != movedPos) { movedPos = p; movedAt = now; stuckSaid = 0L }
        wantsPlay = player.playWhenReady
        val held = running() && now - movedAt >= Stuck.AFTER_MS
        playing = player.isPlaying && !held
        buffering = player.playbackState == Player.STATE_BUFFERING || held
        if (held && now - stuckSaid >= 5_000) {
            stuckSaid = now
            val v = player.videoDecoderCounters?.let { it.ensureUpdated(); "${it.queuedInputBufferCount}/${it.renderedOutputBufferCount}" }
            val a = player.audioDecoderCounters?.let { it.ensureUpdated(); "${it.queuedInputBufferCount}/${it.renderedOutputBufferCount}" }
            Trace.say("stuck ${now - movedAt} ms: state=${player.playbackState} ahead=${player.totalBufferedDuration} ms held=${allocator.totalBytesAllocated shr 20} MB of ${capBytes shr 20} MB silent=${meter.msSinceLastByte()} ms video in/out=$v sound in/out=$a")
        }
    }
    override val bufferedAheadMs: Long get() = player.totalBufferedDuration
    override val msSinceLastByte: Long? get() = meter.msSinceLastByte()
    override val throughputKbps: Int? get() = meter.kbps()
    @Volatile override var seeks = 0; private set
    override var halted by mutableStateOf<String?>(null); private set
    private val audio = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val text = SidecarText(http, main) { player.currentPosition + offsetMs }.also { it.onNote = { n -> subtitleNote = n } }
    override fun shiftSubtitles(ms: Int): Boolean = text.shift(ms)
    private fun halt(why: String) { if (player.playWhenReady) { Trace.say("halt: $why"); player.pause(); halted = why } }
    private val tvCheck = Runnable {
        val present = runCatching { audio?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type } }.getOrNull() ?: return@Runnable
        Trace.say("outputs after ${Outputs.HDMI_GRACE_MS} ms: $present")
        if (Outputs.tvStillGone(present)) halt(Outputs.TV_GONE)
    }
    // The app decides what a lost output means. Left to Media3, the HDMI output dropping for a moment
    // while the TV changes mode paused the film for good.
    private val outputs = object : android.media.AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) { Trace.say("outputs added: ${added.map { it.type }}") }
        override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
            Trace.say("outputs removed: ${removed.map { it.type }}")
            when (Outputs.removed(removed.map { it.type })) {
                Outputs.Act.PauseNow -> halt(Outputs.HEADPHONES_GONE)
                Outputs.Act.CheckLater -> { main.removeCallbacks(tvCheck); main.postDelayed(tvCheck, Outputs.HDMI_GRACE_MS) }
                Outputs.Act.Nothing -> Unit
            }
        }
    }

    private var lift = 0f
    private var ownSubtitles: androidx.media3.ui.SubtitleView? = null
    override fun applySubtitleStyle(style: SubtitleStyle) { this.style = style; view?.let { styleSubtitles(it, style, lift, ownSubtitles) } }
    override fun liftSubtitles(covered: Float) { val lift = covered; text.covered = lift; if (lift != this.lift) { this.lift = lift; view?.let { styleSubtitles(it, style, lift, ownSubtitles) } } }

    init {
        val data = OkHttpDataSource.Factory(http).setTransferListener(OpenTrace(meter))
        val base = OwnDecoder.renderers(context, ownSound)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(FireTvCodecs.selector(avoidDolbyVision))
        val renderers = ass?.let { AssRenderersFactory(it, base) } ?: base
        val sources = ass?.let { h ->
            val parser = AssSubtitleParserFactory(h)
            DefaultMediaSourceFactory(data, DefaultExtractorsFactory().withAssMkvSupport(parser, h)).setSubtitleParserFactory(parser)
        } ?: DefaultMediaSourceFactory(context).setDataSourceFactory(data)
        // The buffer fits the memory this device gives the app, so a high-bitrate film cannot fill it to the limit.
        val budget = BufferBudget.bytes(Runtime.getRuntime().maxMemory())
        val window = BufferBudget.windowMs(budget, needKbps)
        // Time comes first. Media3's own rule stops reading once the bytes are in, even while one track has nothing
        // left to play, and the film then stands still for good. Here the player reads until it holds the window of
        // every track, and the cap keeps memory safe when a track never arrives.
        val load = CappedLoad(
            androidx.media3.exoplayer.DefaultLoadControl.Builder().setAllocator(allocator)
                .setBufferDurationsMs(window, window, 1_000, 2_000)
                .setTargetBufferBytes(budget).setPrioritizeTimeOverSizeThresholds(true).build()
        ) { allocator.totalBytesAllocated < capBytes }
        Trace.say("buffer ${window / 1000} s within ${budget shr 20} MB, cap ${capBytes shr 20} MB of heap ${Runtime.getRuntime().maxMemory() shr 20} MB")
        val soundAttributes = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        // 0.45.4 read the attributes from the player one line before the player existed, and the line never printed.
        // A report which fails says so now.
        runCatching { Trace.say(OwnDecoder.setReport(context, soundAttributes)) }
            .onFailure { e -> Trace.say("sound: the set report failed: ${e.javaClass.simpleName}: ${e.message?.take(100)}") }
        player = ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(sources)
            .setLoadControl(load)
            .setAudioAttributes(soundAttributes, true)
            .setHandleAudioBecomingNoisy(false)
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        ass?.init(player)
        pulse = android.os.Handler(player.playbackLooper)
        // Alexa and the remote's media keys reach the player through the session.
        // A play from outside the app in the seconds after the Fire TV wakes is refused: on a Cube woken with the TV off
        // the film started again by itself and played to a dark room (0.46.1 retest). The viewer's own keys pass.
        val gated = object : androidx.media3.common.ForwardingPlayer(player) {
            override fun play() { if (PlayGate.lets("play")) super.play() }
            override fun setPlayWhenReady(playWhenReady: Boolean) { if (!playWhenReady || PlayGate.lets("playWhenReady")) super.setPlayWhenReady(playWhenReady) }
        }
        session = runCatching {
            MediaSession.Builder(context, gated).setId(Brand.KEY + "-" + UUID.randomUUID())
                .setCallback(object : MediaSession.Callback {
                    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                        Trace.say("media session: ${controller.packageName} connected")
                        return super.onConnect(session, controller)
                    }
                }).build()
        }.getOrNull()
        val subs = piped.map { (t, u) ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(u))
                .setId(t.trackId)
                .setLanguage(t.language)
                .setLabel(t.label)
                .setMimeType(subtitleMime(SubtitleForm.of(t.codec, u)))
                .setSelectionFlags(if (t.forced) C.SELECTION_FLAG_FORCED else 0)
                .build()
        }
        val item = MediaItem.Builder().setUri(url).setSubtitleConfigurations(subs)
            .apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                mark()
                ended = p.playbackState == Player.STATE_ENDED
                if (p.duration != C.TIME_UNSET) durationMs = p.duration
            }
            override fun onPlaybackStateChanged(state: Int) { Trace.say("state=$state") }
            override fun onPlaybackSuppressionReasonChanged(reason: Int) { Trace.say("suppressed=$reason") }
            override fun onRenderedFirstFrame() { begun = true; Trace.say("first frame") }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                Trace.say("playWhenReady=$playWhenReady reason=$reason")
                if (playWhenReady) halted = null
                else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) halted = Outputs.SOUND_TAKEN
            }
            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) seeks++
            }
            override fun onTracksChanged(tracks: Tracks) {
                pendingSubtitle?.let { if (selectText(it)) pendingSubtitle = null }
                pendingAudio?.let { want ->
                    val listed = tracks.groups.count { it.type == C.TRACK_TYPE_AUDIO }
                    if (listed == 0) return@let
                    pendingAudio = null
                    if (app.aurora.silo.lounge.SoundPick.fits(listed, audioCount) && selectAudio(want)) Trace.say("sound: track ${want + 1} of $listed selected")
                    else Trace.say("sound: track ${want + 1} not selected, the stream lists $listed of $audioCount")
                }
                refreshStats()
            }
            override fun onPlayerError(e: PlaybackException) {
                val renderer = (e as? androidx.media3.exoplayer.ExoPlaybackException)?.takeIf { it.type == androidx.media3.exoplayer.ExoPlaybackException.TYPE_RENDERER }?.rendererName
                ownSoundFailed = app.aurora.silo.lounge.OwnSound.failed(renderer)
                errorFormat = (e as? androidx.media3.exoplayer.ExoPlaybackException)?.rendererFormat
                Trace.say("error ${e.errorCodeName}" + (renderer?.let { " in $it" } ?: ""))
                errorKind = when (e.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> null
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "stream_http_error"
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED, PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED, PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> "container_error"
                    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> "audio_renderer_error"
                    in 4000..4999 -> "decoder_error"
                    else -> if (e.errorCode in 2000..2999) null else "decoder_error"
                }
                val status = (e.cause as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
                if (status != null) Trace.say("error: the server answered $status")
                error = when (e.errorCode) {
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> StreamFault.refused(status)
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> StreamFault.FILE
                    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED, PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED -> StreamFault.SOUND
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED, PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED, PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODING_FAILED -> StreamFault.DAMAGED
                    in 2000..2999 -> StreamFault.DROPPED
                    else -> StreamFault.STOPPED
                }
            }
        })
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onVideoDecoderInitialized(t: AnalyticsListener.EventTime, name: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                stats = stats.copy(videoDecoder = name)
            }
            override fun onAudioDecoderInitialized(t: AnalyticsListener.EventTime, name: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                stats = stats.copy(audioDecoder = name)
                decoderAt = android.os.SystemClock.elapsedRealtime()
                Trace.say("sound: decoder $name")
            }
            override fun onAudioTrackInitialized(t: AnalyticsListener.EventTime, config: androidx.media3.exoplayer.audio.AudioSink.AudioTrackConfig) {
                // Anything but PCM is a bitstream: Dolby or DTS on its way to the receiver, as it is in the file.
                speedLocked = !androidx.media3.common.util.Util.isEncodingLinearPcm(config.encoding)
                outputAt = android.os.SystemClock.elapsedRealtime()
                Trace.say(app.aurora.silo.lounge.Jam.output(!speedLocked, Integer.bitCount(config.channelConfig), config.sampleRate, config.bufferSize))
                // A bitstream opens no decoder here: whatever decoder opened last belongs to another track.
                if (speedLocked) stats = stats.copy(audioDecoder = app.aurora.silo.lounge.OwnSound.RECEIVER)
                if (speedLocked && speed != 1f) { player.playbackParameters = PlaybackParameters.DEFAULT; speed = 1f }
                // Night mode belongs to sound the Fire TV decodes. A new bitstream output drops it before it can break the sound.
                if (speedLocked && night != null) { runCatching { night?.release() }; night = null; nightMode = false; voices = 0; Trace.say("night mode: off, this sound goes to the receiver as a bitstream") }
            }
            // The life of the sound output, in the log: a picture which freezes with film in hand is read from these lines.
            override fun onAudioTrackReleased(t: AnalyticsListener.EventTime, config: androidx.media3.exoplayer.audio.AudioSink.AudioTrackConfig) { Trace.say("sound: output closed") }
            override fun onAudioPositionAdvancing(t: AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
                Trace.say("sound: output moving, ${android.os.SystemClock.elapsedRealtime() - outputAt} ms after it opened")
            }
            override fun onAudioUnderrun(t: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (now - drySaid >= 5_000) { drySaid = now; Trace.say("sound: output ran dry, last fed $elapsedSinceLastFeedMs ms before") }
            }
            override fun onAudioSinkError(t: AnalyticsListener.EventTime, e: Exception) { Trace.say("sound: output error ${e.javaClass.simpleName}: ${e.message?.take(120)}") }
            // The decoders learn their formats after the tracks are listed. Read then, the Audio row was empty.
            override fun onAudioInputFormatChanged(t: AnalyticsListener.EventTime, format: androidx.media3.common.Format, reuse: androidx.media3.exoplayer.DecoderReuseEvaluation?) {
                // A bitstream handed to the receiver opens no decoder. The name of the decoder before it must not stay
                // on the Audio row: after TrueHD, Dolby Digital read "(decoded by the app)".
                // The app's decoder opens just before this call, the device's just after it: a name set in the last
                // moment belongs to this track, an older one to the track before.
                if (reuse == null && stats.audioDecoder != null && android.os.SystemClock.elapsedRealtime() - decoderAt > 500) stats = stats.copy(audioDecoder = null)
                refreshStats()
                // What plays, as the player has it: the check on what the lines above asked for.
                val groups = audioGroups()
                val at = groups.indexOfFirst { it.isSelected }
                Trace.say("sound: playing ${format.sampleMimeType} ${format.channelCount} ch" + if (at >= 0) ", track ${at + 1} of ${groups.size} in the file" else "")
            }
            override fun onVideoInputFormatChanged(t: AnalyticsListener.EventTime, format: androidx.media3.common.Format, reuse: androidx.media3.exoplayer.DecoderReuseEvaluation?) { refreshStats() }
            override fun onDroppedVideoFrames(t: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                stats = stats.copy(droppedFrames = stats.droppedFrames + droppedFrames)
            }
        })
        player.setMediaItem(item, startMs)
        player.prepare()
        player.playWhenReady = true
        runCatching { audio?.registerAudioDeviceCallback(outputs, main) }
        showSubtitle(initialSubtitle)
    }

    private fun refreshStats() {
        val v = player.videoFormat
        val a = player.audioFormat
        stats = stats.copy(
            video = v?.let { f -> listOfNotNull(f.codecs ?: f.sampleMimeType, if (f.height > 0) "${f.width}x${f.height}" else null, if (f.frameRate > 0) "%.3f fps".format(f.frameRate) else null).joinToString(" · ") },
            audio = a?.let { f -> listOfNotNull(f.codecs ?: f.sampleMimeType, if (f.channelCount > 0) "${f.channelCount} ch" else null, if (f.sampleRate > 0) "${f.sampleRate / 1000} kHz" else null).joinToString(" · ") },
            audioChannels = a?.channelCount?.takeIf { it > 0 },
        )
    }

    override fun play() { if (ended) player.seekTo(0); player.play() }
    override fun pause() = player.pause()
    override fun seekTo(ms: Long) {
        val to = ms.coerceAtLeast(0)
        jumpedAt = android.os.SystemClock.elapsedRealtime()
        // After a jam which followed a jump, the decoders and the sound output are opened anew for each jump.
        if (jumpsRestart && seekable) { player.stop(); player.seekTo(to); player.prepare() } else player.seekTo(to)
        positionMs = ms
    }
    override fun changeSpeed(s: Float) { if (speedLocked && s != 1f) return; player.playbackParameters = PlaybackParameters(s); speed = s }
    override fun tick() {
        feelPulse()
        mark()
        positionMs = player.currentPosition
        if (player.duration != C.TIME_UNSET) durationMs = player.duration
        player.videoFormat?.let { f ->
            if (f.frameRate > 0 && videoFrameRate != f.frameRate) videoFrameRate = f.frameRate
            if (f.height > 0 && videoHeight != f.height) videoHeight = f.height
        }
    }
    override fun release() {
        text.release()
        main.removeCallbacks(tvCheck)
        runCatching { audio?.unregisterAudioDeviceCallback(outputs) }
        runCatching { night?.release() }
        session?.release()
        val thread = player.playbackLooper.thread
        pulse?.removeCallbacks(alive); pulse = null
        player.release()
        // The styled-subtitle engine holds native memory of its own: fonts, tracks, a renderer. It was never given back.
        runCatching { ass?.release() }
        PlayerHealth.closed(thread, main)
    }

    override fun setNightMode(on: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        // Sound sent to the receiver as a bitstream stays out of it. On a Cube an effect on a Dolby Digital+
        // bitstream broke the output: the Fire TV decoded the sound to 2 channels instead, and turning the
        // mode off did not bring the bitstream back until the next start (0.46.1 retest).
        if (on && speedLocked) { Trace.say("night mode: not on a bitstream, the receiver decodes this sound"); return false }
        nightMode = on
        return shapeSound()
    }

    override fun setVoices(level: Int): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        if (level > 0 && speedLocked) { Trace.say("voices: not on a bitstream, the receiver decodes this sound"); return false }
        voices = level.coerceIn(0, 2)
        return shapeSound()
    }

    /** Night mode and louder voices are one effect on the decoded mix, built anew for each change. */
    private fun shapeSound(): Boolean {
        runCatching { night?.release() }
        night = null
        if (!nightMode && voices == 0) return true
        if (Build.VERSION.SDK_INT < 28) return false
        // Quieter peaks, louder speech: a compressor-limiter on the decoded mix. A bitstream to the receiver skips it.
        return runCatching {
            val cfg = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, voices > 0, if (voices > 0) VoiceShape.bands.size else 0, false, 0, false, 0, true).build()
            DynamicsProcessing(0, player.audioSessionId, cfg).apply {
                if (voices > 0) VoiceShape.bands.forEachIndexed { i, b -> setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, b.upToHz, b.gain(voices))) }
                // Night mode holds the peaks down hard. Louder voices alone keep a ceiling over the raised band, so no line clips.
                setLimiterAllChannelsTo(if (nightMode) DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 4f, -24f, 9f) else DynamicsProcessing.Limiter(true, true, 0, 1f, 80f, 8f, -3f, 0f))
                enabled = true
            }
        }.onSuccess { night = it }.isSuccess
    }

    override fun showSubtitle(track: SubtitleTrack?, peek: Boolean): Boolean {
        val b = player.trackSelectionParameters.buildUpon()
        val file = drawn.firstOrNull { it.first.trackId == track?.trackId }
        // Picture subtitles are cut out of the film by the server, minutes of work on a 4K film. Nobody chose this
        // showing, so it is not worth that: on the device a rewind with subtitles off started it, and the next start failed.
        if (peek && file != null && app.aurora.silo.Sup.isPicture(file.first.codec, file.second)) return false
        if (file != null) {
            // A subtitle file: the app fetches and draws it. The player's own text tracks go quiet.
            pendingSubtitle = null
            player.trackSelectionParameters = b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).clearOverridesOfType(C.TRACK_TYPE_TEXT).build()
            text.show(file.first, file.second, peek)
            return true
        }
        text.hide()
        if (track == null) {
            pendingSubtitle = null
            player.trackSelectionParameters = b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).clearOverridesOfType(C.TRACK_TYPE_TEXT).build()
            return true
        }
        if (track.delivery != "sidecar" && embedded.none { it.trackId == track.trackId }) return false
        // Turning on a track the stream carries makes the player read again from the playhead. One long response
        // with no index can only be read from its first byte, so the film would stand still while minutes of it
        // are fetched again. Once such a stream runs, the server opens a new one with the subtitle in it.
        if (track.delivery != "sidecar" && !seekable && begun) return false
        player.trackSelectionParameters = b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        if (selectText(track)) { pendingSubtitle = null; return true }
        // Tracks are not listed until the stream loads; pick it once they are.
        pendingSubtitle = track
        return true
    }

    /** Selects a text track by its Silo id (sidecars) or its place among the stream's own tracks (embedded). */
    private fun selectText(track: SubtitleTrack): Boolean {
        val groups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        if (groups.isEmpty()) return false
        val match = if (track.delivery == "sidecar") {
            groups.firstNotNullOfOrNull { g -> (0 until g.length).firstOrNull { g.getTrackFormat(it).id?.endsWith(track.trackId) == true }?.let { g to it } }
        } else {
            val own = groups.filter { g -> (0 until g.length).none { i -> sidecarIds.any { id -> g.getTrackFormat(i).id?.endsWith(id) == true } } }
            val place = embedded.sortedBy { it.combinedIndex }.indexOfFirst { it.trackId == track.trackId }
            if (place >= 0 && own.size == embedded.size) own[place] to 0
            else own.firstOrNull { g -> val f = g.getTrackFormat(0); sameLanguage(f.language, track.language) && ((f.selectionFlags and C.SELECTION_FLAG_FORCED) != 0) == track.forced }?.let { it to 0 }
        } ?: return false
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(match.first.mediaTrackGroup, match.second)).build()
        return true
    }

    override fun showAudio(index: Int, count: Int): Boolean {
        val groups = audioGroups()
        // Only a stream that carries every audio track of the file can switch here; a transcode carries one.
        if (groups.size != count || index !in groups.indices) return false
        return selectAudio(index)
    }

    /**
     * The sound tracks in the file's own order. The player lists them renderer by renderer: with the app's own
     * decoder beside the device's, the tracks only the app decodes come after the others, whatever the file says.
     * The plan, the panel and the twin rule all count in the file.
     */
    private fun audioGroups(): List<Tracks.Group> {
        val listed = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        @Suppress("DEPRECATION") val file = player.currentTrackGroups
        return app.aurora.silo.lounge.SoundPick.inFileOrder(listed) { file.indexOf(it.mediaTrackGroup) }
    }

    private fun selectAudio(index: Int): Boolean {
        val g = audioGroups().getOrNull(index) ?: return false
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)).build()
        return true
    }

    private fun sameLanguage(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        fun norm(x: String) = runCatching { java.util.Locale.forLanguageTag(x).isO3Language }.getOrNull()?.takeIf { it.isNotEmpty() } ?: x.lowercase()
        return norm(a) == norm(b)
    }

    private var fit = PictureFit.Fit
    override fun setFit(fit: PictureFit) { this.fit = fit; view?.resizeMode = resizeOf(fit) }
    private fun resizeOf(f: PictureFit) = when (f) {
        PictureFit.Fit -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        // Media3's names run the other way: ZOOM fills and trims, FILL stretches.
        PictureFit.Fill -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        PictureFit.Stretch -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    @Composable
    override fun Surface(modifier: Modifier) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    resizeMode = resizeOf(fit)
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    ass?.let { h -> subtitleView?.addView(AssSubtitleView(ctx, h)) }
                    // The app's own subtitle lines sit in the same frame as the player's, so both follow the picture.
                    val own = androidx.media3.ui.SubtitleView(ctx)
                    (subtitleView?.parent as? ViewGroup)?.let { frame -> frame.addView(own, frame.indexOfChild(subtitleView) + 1, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
                    ownSubtitles = own
                    styleSubtitles(this, style, lift, own)
                    text.view = own
                    view = this
                    player = this@ExoEngine.player
                }
            },
            onRelease = { it.player = null; view = null; text.view = null; ownSubtitles = null },
            modifier = modifier,
        )
    }
}

/**
 * The reader for a subtitle file follows the form its bytes arrive in. Silo lists an SRT track as "subrip" and
 * serves it as WebVTT: read by its codec, every line was dropped and the screen stayed empty.
 */
internal fun subtitleMime(form: SubtitleForm): String = when (form) {
    SubtitleForm.SubRip -> MimeTypes.APPLICATION_SUBRIP
    SubtitleForm.Ssa -> MimeTypes.TEXT_SSA
    SubtitleForm.Ttml -> MimeTypes.APPLICATION_TTML
    SubtitleForm.WebVtt -> MimeTypes.TEXT_VTT
}

/**
 * Louder voices: speech lives between 300 Hz and 4 kHz, and its consonants at the top of that. The band
 * rises, and rumble and hiss step back, so words stand out at the same volume.
 */
internal object VoiceShape {
    class Band(val upToHz: Float, private val clearer: Float, private val louder: Float) { fun gain(level: Int) = if (level >= 2) louder else clearer }
    val bands = listOf(Band(200f, -4f, -8f), Band(900f, 1f, 2f), Band(4_000f, 4f, 8f), Band(20_000f, -1f, -3f))
    val names = listOf("As mixed", "Clearer", "Loudest")
}

/** A clock over the title's artwork. Lets the demo show every player feature. */
class DemoEngine(private val art: String?, private val duration: Long, start: Long, private val scope: CoroutineScope) : Engine {
    companion object {
        /** Tests set this to stand in for a surround bitstream, where speed can't change. */
        @Volatile var lockSpeed = false
    }
    override var positionMs by mutableLongStateOf(start); private set
    override val durationMs get() = duration
    override var playing by mutableStateOf(true); private set
    override var buffering by mutableStateOf(false); private set
    override val ended get() = positionMs >= duration
    override val error: String? = null
    override var begun by mutableStateOf(false); private set
    override fun shiftSubtitles(ms: Int) = true
    override var speed by mutableFloatStateOf(1f); private set
    private var job: Job? = null
    /** The still is there to be drawn, or there is none. */
    @Volatile private var drawn = art == null
    private var waits = 0

    init { run() }

    private fun run() {
        job?.cancel()
        job = scope.launch {
            buffering = true; delay(400)
            // As with a film, nothing has begun until there is a picture to show.
            while (!begun && !drawn && waits++ < 60) delay(50)
            buffering = false; begun = true
            while (isActive) {
                delay(250)
                if (playing) positionMs = (positionMs + (250 * speed).toLong()).coerceAtMost(duration)
                if (positionMs >= duration) playing = false
            }
        }
    }

    override fun play() { if (ended) positionMs = 0; playing = true }
    override fun pause() { playing = false }
    override fun seekTo(ms: Long) { positionMs = ms.coerceIn(0, duration); run() }
    override val speedLocked get() = lockSpeed
    override fun changeSpeed(s: Float) { if (!lockSpeed || s == 1f) speed = s }
    private var demoSub by mutableStateOf<SubtitleTrack?>(null)
    private var demoStyle by mutableStateOf(SubtitleStyle())
    override fun showSubtitle(track: SubtitleTrack?, peek: Boolean): Boolean { demoSub = track; return true }
    override fun showAudio(index: Int, count: Int) = true
    override var nightMode by mutableStateOf(false); private set
    override fun setNightMode(on: Boolean): Boolean { nightMode = on; return true }
    override var voices by mutableIntStateOf(0); private set
    override fun setVoices(level: Int): Boolean { voices = level; return true }
    override val stats get() = StreamStats("hevc · 3840x2160 · 23.976 fps", "demo", "eac3 · 6 ch · 48 kHz", "demo")
    override val bufferedAheadMs: Long get() = 24_000
    override val throughputKbps: Int? get() = 18_400
    override fun applySubtitleStyle(style: SubtitleStyle) { demoStyle = style }
    private var demoCovered by mutableFloatStateOf(0f)
    override fun liftSubtitles(covered: Float) { demoCovered = covered }
    override fun tick() {}
    override fun release() { job?.cancel() }

    var demoFit by mutableStateOf(PictureFit.Fit); private set
    override fun setFit(fit: PictureFit) { demoFit = fit }

    @Composable
    override fun Surface(modifier: Modifier) {
        val t = rememberInfiniteTransition(label = "demo-kenburns")
        val s by t.animateFloat(1.04f, 1.14f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Reverse), label = "demo-scale")
        // On its way back to a page the film comes to rest on that page's own crop: the two are one picture as they blend.
        val nav = app.aurora.tv.ui.nav.LocalNav.current
        val roam by androidx.compose.animation.core.animateFloatAsState(if (nav.current is app.aurora.tv.ui.nav.Route.Player) 1f else 0f, tween(app.aurora.tv.ui.nav.Lift.SETTLE_MS), label = "demo-rest")
        // The demo has no bars to lose: Fill moves in and Stretch widens, so the setting shows.
        val fx = when (demoFit) { PictureFit.Fit -> 1f; PictureFit.Fill -> 1.2f; PictureFit.Stretch -> 1.18f }
        val fy = if (demoFit == PictureFit.Fill) 1.2f else 1f
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val still = app.aurora.tv.LocalGraph.current.catalog.imageUrl(art)
        androidx.compose.runtime.LaunchedEffect(still) {
            if (still != null) coil3.SingletonImageLoader.get(ctx).execute(coil3.request.ImageRequest.Builder(ctx).data(still).memoryCacheKey(still).build())
            drawn = true
        }
        Box(modifier.fillMaxSize()) {
            Art(art, Modifier.fillMaxSize().graphicsLayer { scaleX = 1f + (s * fx - 1f) * roam; scaleY = 1f + (s * fy - 1f) * roam }, placeholder = androidx.compose.ui.graphics.Color.Black)
            if (demoSub != null) Box(Modifier.fillMaxSize()) { app.aurora.tv.ui.screens.SubtitlePreview(demoStyle, "We were never meant to find this place.", Modifier.fillMaxSize(), covered = demoCovered) }
        }
    }
}

/** Silo's shared subtitle style mapped onto Media3's caption view. */
fun styleSubtitles(view: PlayerView, s: SubtitleStyle, lift: Float = 0f, own: androidx.media3.ui.SubtitleView? = null) {
    view.subtitleView?.let { styleSubtitleView(it, s, lift) }
    own?.let { styleSubtitleView(it, s, lift) }
}

/** The app's own letters, bold: what subtitles are set in unless the style asks for another face. The system's stand in for any sign they lack. */
private var reading: Typeface? = null
private fun readingFace(c: android.content.Context): Typeface =
    reading ?: (runCatching { androidx.core.content.res.ResourcesCompat.getFont(c, app.aurora.tv.R.font.aurora_bold) }.getOrNull() ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)).also { reading = it }

/** One look for every subtitle line, the player's and the app's own. */
fun styleSubtitleView(sv: androidx.media3.ui.SubtitleView, s: SubtitleStyle, lift: Float) {
    fun argb(hex: String, opacity: Int): Int {
        val c = runCatching { android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex") }.getOrDefault(android.graphics.Color.WHITE)
        return (c and 0x00FFFFFF) or ((opacity.coerceIn(0, 100) * 255 / 100) shl 24)
    }
    val face = when (s.fontFamily) { "serif" -> Typeface.SERIF; "monospace" -> Typeface.MONOSPACE; else -> readingFace(sv.context) }
    val box = s.backgroundStyle == "box"
    val edge = when {
        s.backgroundStyle == "outline" || s.textOutline -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
        s.backgroundStyle == "shadow" -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        box -> CaptionStyleCompat.EDGE_TYPE_NONE
        else -> CaptionStyleCompat.EDGE_TYPE_NONE
    }
    sv.setApplyEmbeddedStyles(true)
    sv.setApplyEmbeddedFontSizes(false)
    sv.setStyle(CaptionStyleCompat(
        argb(s.fontColor, s.textOpacity),
        if (box) argb(s.backgroundColor, s.backgroundOpacity) else 0,
        0, edge,
        if (s.backgroundStyle == "outline" || s.textOutline) argb(s.textOutlineColor, 100) else 0xCC000000.toInt(),
        if (face === reading) face else Typeface.create(face, Typeface.BOLD),
    ))
    sv.setFractionalTextSize(s.heightFraction)
    // Top: room for two lines at the chosen size, so the first line never leaves the screen.
    val top = (1f - s.heightFraction * 2.8f - 0.06f).coerceIn(0.5f, 0.85f)
    val base = when (s.position) { "lower-third" -> 0.22f; "top" -> top; else -> 0.08f }
    sv.setBottomPaddingFraction(if (s.position != "top") maxOf(base, lift) else base)
}

/**
 * Times media bytes as Silo's contract asks: only while they flow, from a response's first
 * body byte to its last. Waits for the first byte and gaps between requests never count,
 * so a transcode the server produces slowly doesn't read as a slow link.
 */
/**
 * Says in the log how long each request for the stream took to answer. A film which shows its first picture after
 * twenty seconds spent them somewhere: on the server before its first byte, or on the way. The first requests of
 * a stream are all logged, later ones only when slow, so a stream cut into segments does not fill the log.
 */
class OpenTrace(private val next: androidx.media3.datasource.TransferListener, private val clock: () -> Long = android.os.SystemClock::elapsedRealtime) : androidx.media3.datasource.TransferListener {
    private val asked = java.util.concurrent.ConcurrentHashMap<androidx.media3.datasource.DataSource, Long>()
    private val answered = java.util.concurrent.ConcurrentHashMap<androidx.media3.datasource.DataSource, Long>()
    private val count = java.util.concurrent.atomic.AtomicInteger()
    override fun onTransferInitializing(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean) {
        if (isNetwork) asked[source] = clock()
        next.onTransferInitializing(source, spec, isNetwork)
    }
    override fun onTransferStart(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean) {
        val t = asked.remove(source)
        if (isNetwork && t != null) {
            val ms = clock() - t
            val n = count.incrementAndGet()
            if (app.aurora.silo.lounge.StallWords.worthALine(n, ms)) { answered[source] = clock(); Trace.say(app.aurora.silo.lounge.StallWords.open(n, spec.position, ms)) }
        }
        next.onTransferStart(source, spec, isNetwork)
    }
    override fun onBytesTransferred(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean, n: Int) {
        val t = answered.remove(source)
        if (t != null && clock() - t >= app.aurora.silo.lounge.StallWords.SLOW_MS) Trace.say("request at ${spec.position shr 20} MB: first bytes ${clock() - t} ms after the answer")
        next.onBytesTransferred(source, spec, isNetwork, n)
    }
    override fun onTransferEnd(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean) {
        asked.remove(source); answered.remove(source)
        next.onTransferEnd(source, spec, isNetwork)
    }
}

class LinkMeter(private val clock: () -> Long = android.os.SystemClock::elapsedRealtime) : androidx.media3.datasource.TransferListener {
    private var bytes = 0L
    private var flowMs = 0L
    private var lastRead = 0L
    @Volatile private var lastByte = 0L

    override fun onTransferInitializing(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean) {}
    @Synchronized override fun onTransferStart(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean) { lastRead = 0 }
    @Synchronized override fun onBytesTransferred(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean, n: Int) {
        if (!isNetwork || n <= 0) return
        val t = clock()
        // A gap over half a second is the link idle (buffer full) or the server busy, not transfer time.
        if (lastRead > 0 && t - lastRead < 500) flowMs += t - lastRead
        bytes += n
        lastRead = t
        lastByte = t
    }
    @Synchronized override fun onTransferEnd(source: androidx.media3.datasource.DataSource, spec: androidx.media3.datasource.DataSpec, isNetwork: Boolean) { lastRead = 0 }

    fun msSinceLastByte(): Long? = lastByte.takeIf { it > 0 }?.let { clock() - it }

    /** Bits per millisecond is kbps. Under a second of flow, or under 100 kbps, is no reading. */
    @Synchronized fun kbps(): Int? = if (flowMs < 1000) null else (bytes * 8 / flowMs).toInt().takeIf { it >= 100 }
}

/** Media3's load rule with one more on top: never read past the memory cap, whatever the clock says. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class CappedLoad(private val inner: androidx.media3.exoplayer.LoadControl, private val room: () -> Boolean) : androidx.media3.exoplayer.LoadControl {
    override fun getAllocator(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.getAllocator(playerId)
    override fun onPrepared(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.onPrepared(playerId)
    override fun onTracksSelected(parameters: androidx.media3.exoplayer.LoadControl.Parameters, trackGroups: androidx.media3.exoplayer.source.TrackGroupArray, trackSelections: Array<out androidx.media3.exoplayer.trackselection.ExoTrackSelection?>) =
        inner.onTracksSelected(parameters, trackGroups, trackSelections)
    override fun onStopped(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.onStopped(playerId)
    override fun onReleased(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.onReleased(playerId)
    override fun getBackBufferDurationUs(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.getBackBufferDurationUs(playerId)
    override fun retainBackBufferFromKeyframe(playerId: androidx.media3.exoplayer.analytics.PlayerId) = inner.retainBackBufferFromKeyframe(playerId)
    override fun shouldContinueLoading(parameters: androidx.media3.exoplayer.LoadControl.Parameters): Boolean = room() && inner.shouldContinueLoading(parameters)
    override fun shouldContinuePreloading(playerId: androidx.media3.exoplayer.analytics.PlayerId, timeline: androidx.media3.common.Timeline, mediaPeriodId: androidx.media3.exoplayer.source.MediaSource.MediaPeriodId, bufferedDurationUs: Long) =
        inner.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)
    override fun shouldStartPlayback(parameters: androidx.media3.exoplayer.LoadControl.Parameters): Boolean = inner.shouldStartPlayback(parameters)
}


/**
 * Players which did not finish closing. A player's thread ends when the player is released. One still alive
 * seconds later is stuck inside the device's decoder or sound output, and holds it. See [app.aurora.silo.lounge.PlayerThread].
 */
object PlayerHealth {
    private const val CHECK_AFTER_MS = 5_000L
    /** How many players of this run of the app never finished closing. */
    @Volatile var leftBusy = 0; private set

    fun closed(thread: Thread, main: android.os.Handler) {
        main.postDelayed({
            if (thread.isAlive) {
                leftBusy++
                Trace.say("a closed player is still busy after $CHECK_AFTER_MS ms ($leftBusy this run)")
                places(thread).forEach { Trace.say(it) }
            }
        }, CHECK_AFTER_MS)
    }

    /** Where the player's threads stand in the code: the given one in full, the other media threads in brief. */
    fun places(thread: Thread): List<String> = runCatching {
        fun frames(t: Thread) = t.stackTrace.map { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        val own = app.aurora.silo.lounge.PlayerThread.place("${thread.name} (${thread.state})", frames(thread))
        val others = Thread.getAllStackTraces().keys
            .filter { it !== thread && (it.name.startsWith("ExoPlayer") || it.name.startsWith("MediaCodec") || it.name.contains("AudioTrack")) }
            .take(8).map { app.aurora.silo.lounge.PlayerThread.place("${it.name} (${it.state})", frames(it), most = 6) }
        listOf(own) + others
    }.getOrDefault(emptyList())

    /** Starts the app again from nothing, on [uri] when given. The only cure for a decoder a dead player still holds. */
    fun restart(context: android.content.Context, uri: android.net.Uri? = null) {
        val app = context.applicationContext
        val launch = app.packageManager.getLeanbackLaunchIntentForPackage(app.packageName) ?: app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        val i = android.content.Intent.makeRestartActivityTask(launch.component)
        if (uri != null) { i.action = android.content.Intent.ACTION_VIEW; i.data = uri }
        Trace.say("restarting the app" + (uri?.let { " at $it" } ?: ""))
        app.startActivity(i)
        Runtime.getRuntime().exit(0)
    }
}
