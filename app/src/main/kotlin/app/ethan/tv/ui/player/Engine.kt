@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.ethan.tv.ui.player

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
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import app.ethan.silo.SubtitleStyle
import app.ethan.silo.SubtitleTrack
import app.ethan.tv.ui.components.Art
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
interface Engine {
    val positionMs: Long
    val durationMs: Long
    val playing: Boolean
    val buffering: Boolean
    val ended: Boolean
    val error: String?
    val speed: Float

    fun play()
    fun pause()
    fun seekTo(ms: Long)
    fun changeSpeed(s: Float)
    /** Shows a subtitle the stream carries. False when the stream lacks it and the server must add it. */
    fun showSubtitle(track: SubtitleTrack?): Boolean
    fun release()

    /** Pulls position from the engine into observable state. Called on a short timer. */
    fun tick()

    /** Text subtitles drawn in the profile's style from Silo. */
    fun applySubtitleStyle(style: SubtitleStyle) {}
    /** The video's frame rate and size once known, for matching the TV's display mode. */
    val videoFrameRate: Float? get() = null
    val videoHeight: Int? get() = null

    @Composable
    fun Surface(modifier: Modifier)
}

class ExoEngine(
    context: Context,
    http: OkHttpClient,
    url: String,
    hls: Boolean,
    sidecars: List<Pair<SubtitleTrack, String>>,
    startMs: Long,
    initialSubtitle: SubtitleTrack?,
) : Engine {
    private val player: ExoPlayer

    override var positionMs by mutableLongStateOf(startMs); private set
    override var durationMs by mutableLongStateOf(0L); private set
    override var playing by mutableStateOf(false); private set
    override var buffering by mutableStateOf(true); private set
    override var ended by mutableStateOf(false); private set
    override var error by mutableStateOf<String?>(null); private set
    override var speed by mutableFloatStateOf(1f); private set
    override var videoFrameRate by mutableStateOf<Float?>(null); private set
    override var videoHeight by mutableStateOf<Int?>(null); private set
    private var style = SubtitleStyle()
    private var view: PlayerView? = null

    override fun applySubtitleStyle(style: SubtitleStyle) { this.style = style; view?.let { styleSubtitles(it, style) } }

    init {
        val data = OkHttpDataSource.Factory(http)
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        player = ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(data))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        val subs = sidecars.map { (t, u) ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(u))
                .setId(t.trackId)
                .setLanguage(t.language)
                .setLabel(t.label)
                .setMimeType(subtitleMime(t.codec, u))
                .setSelectionFlags(if (t.forced) C.SELECTION_FLAG_FORCED else 0)
                .build()
        }
        val item = MediaItem.Builder().setUri(url).setSubtitleConfigurations(subs)
            .apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                playing = p.isPlaying
                buffering = p.playbackState == Player.STATE_BUFFERING
                ended = p.playbackState == Player.STATE_ENDED
                if (p.duration != C.TIME_UNSET) durationMs = p.duration
            }
            override fun onPlayerError(e: PlaybackException) {
                error = when (e.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                        "The connection to your server dropped."
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "Your server refused the stream."
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                        "This Fire TV can't decode this file."
                    else -> "Playback stopped (${e.errorCodeName})."
                }
            }
        })
        player.setMediaItem(item, startMs)
        player.prepare()
        player.playWhenReady = true
        showSubtitle(initialSubtitle)
    }

    override fun play() { if (ended) player.seekTo(0); player.play() }
    override fun pause() = player.pause()
    override fun seekTo(ms: Long) { player.seekTo(ms.coerceAtLeast(0)); positionMs = ms }
    override fun changeSpeed(s: Float) { player.playbackParameters = PlaybackParameters(s); speed = s }
    override fun tick() {
        positionMs = player.currentPosition
        if (player.duration != C.TIME_UNSET) durationMs = player.duration
        player.videoFormat?.let { f ->
            if (f.frameRate > 0 && videoFrameRate != f.frameRate) videoFrameRate = f.frameRate
            if (f.height > 0 && videoHeight != f.height) videoHeight = f.height
        }
    }
    override fun release() = player.release()

    override fun showSubtitle(track: SubtitleTrack?): Boolean {
        val b = player.trackSelectionParameters.buildUpon()
        if (track == null) {
            player.trackSelectionParameters = b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).clearOverridesOfType(C.TRACK_TYPE_TEXT).build()
            return true
        }
        b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        val groups = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        // Sidecar tracks keep their id; embedded tracks are matched by language.
        val match = groups.firstNotNullOfOrNull { g ->
            (0 until g.length).firstOrNull { g.getTrackFormat(it).id?.endsWith(track.trackId) == true }?.let { g to it }
        } ?: groups.firstNotNullOfOrNull { g ->
            (0 until g.length).firstOrNull { g.getTrackFormat(it).language?.startsWith(track.language ?: "\u0000") == true }?.let { g to it }
        }
        if (match != null) {
            player.trackSelectionParameters = b.setOverrideForType(TrackSelectionOverride(match.first.mediaTrackGroup, match.second)).build()
            return true
        }
        // Tracks are not known until the stream loads: fall back to a language preference.
        player.trackSelectionParameters = b.clearOverridesOfType(C.TRACK_TYPE_TEXT).setPreferredTextLanguage(track.language).build()
        return player.currentTracks.groups.isEmpty() || track.delivery == "sidecar"
    }

    @Composable
    override fun Surface(modifier: Modifier) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    styleSubtitles(this, style)
                    view = this
                    player = this@ExoEngine.player
                }
            },
            onRelease = { it.player = null; view = null },
            modifier = modifier,
        )
    }

    private fun subtitleMime(codec: String?, url: String): String {
        val c = (codec ?: url.substringAfterLast('.', "").substringBefore('?')).lowercase()
        return when {
            c.contains("srt") || c.contains("subrip") -> MimeTypes.APPLICATION_SUBRIP
            c.contains("ass") || c.contains("ssa") -> MimeTypes.TEXT_SSA
            c.contains("ttml") || c.contains("dfxp") -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.TEXT_VTT
        }
    }
}

/** A clock over the title's artwork. Lets the demo show every player feature. */
class DemoEngine(private val art: String?, private val duration: Long, start: Long, private val scope: CoroutineScope) : Engine {
    override var positionMs by mutableLongStateOf(start); private set
    override val durationMs get() = duration
    override var playing by mutableStateOf(true); private set
    override var buffering by mutableStateOf(false); private set
    override val ended get() = positionMs >= duration
    override val error: String? = null
    override var speed by mutableFloatStateOf(1f); private set
    private var job: Job? = null

    init { run() }

    private fun run() {
        job?.cancel()
        job = scope.launch {
            buffering = true; delay(400); buffering = false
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
    override fun changeSpeed(s: Float) { speed = s }
    private var demoSub by mutableStateOf<SubtitleTrack?>(null)
    private var demoStyle by mutableStateOf(SubtitleStyle())
    override fun showSubtitle(track: SubtitleTrack?): Boolean { demoSub = track; return true }
    override fun applySubtitleStyle(style: SubtitleStyle) { demoStyle = style }
    override fun tick() {}
    override fun release() { job?.cancel() }

    @Composable
    override fun Surface(modifier: Modifier) {
        val t = rememberInfiniteTransition(label = "demo-kenburns")
        val s by t.animateFloat(1.04f, 1.14f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Reverse), label = "demo-scale")
        Box(modifier.fillMaxSize()) {
            Art(art, Modifier.fillMaxSize().graphicsLayer { scaleX = s; scaleY = s }, placeholder = androidx.compose.ui.graphics.Color.Black)
            if (demoSub != null) app.ethan.tv.ui.screens.SubtitlePreview(demoStyle, "We were never meant to find this place.", Modifier.fillMaxSize())
        }
    }
}

/** Silo's shared subtitle style mapped onto Media3's caption view. */
fun styleSubtitles(view: PlayerView, s: SubtitleStyle) {
    val sv = view.subtitleView ?: return
    fun argb(hex: String, opacity: Int): Int {
        val c = runCatching { android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex") }.getOrDefault(android.graphics.Color.WHITE)
        return (c and 0x00FFFFFF) or ((opacity.coerceIn(0, 100) * 255 / 100) shl 24)
    }
    val face = when (s.fontFamily) { "serif" -> Typeface.SERIF; "monospace" -> Typeface.MONOSPACE; else -> Typeface.SANS_SERIF }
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
        Typeface.create(face, Typeface.BOLD),
    ))
    sv.setFractionalTextSize(s.heightFraction)
    sv.setBottomPaddingFraction(when (s.position) { "lower-third" -> 0.22f; "top" -> 0.85f; else -> 0.08f })
}
