@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import app.aurora.touch.design.G
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import app.aurora.touch.design.Motion
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Aura
import app.aurora.touch.belongs
import app.aurora.touch.after
import app.aurora.touch.WayBack
import app.aurora.touch.SoundWish
import app.aurora.touch.ComingBack
import app.aurora.touch.NextEpisode
import app.aurora.touch.PictureTouches
import app.aurora.touch.PictureQuality
import app.aurora.touch.EpisodeEnd
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import app.aurora.silo.CastMember
import app.aurora.silo.SubtitleResult
import app.aurora.silo.lounge.SubtitleRules
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.Trickplay
import app.aurora.silo.lounge.SleepTimer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import app.aurora.silo.lounge.Ahead
import app.aurora.silo.lounge.BufferBudget
import app.aurora.silo.lounge.DeadLine
import app.aurora.silo.lounge.CueTrim
import app.aurora.silo.lounge.SoundPick
import app.aurora.stream.ChunkedSource
import app.aurora.stream.FirstSound
import app.aurora.stream.IndexGone
import app.aurora.stream.IndexShelf
import app.aurora.stream.KeptFilm
import app.aurora.stream.KeptSource
import app.aurora.stream.FilmLoad
import app.aurora.stream.LinkMeter
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.common.text.CueGroup
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import app.aurora.silo.Chapter
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.findEpisodeAfter
import app.aurora.silo.offline.LocalPlayback
import app.aurora.silo.offline.Net
import app.aurora.silo.PlaybackSession
import app.aurora.silo.PlaybackUnavailable
import app.aurora.silo.ReportOutcome
import app.aurora.silo.StartedPlayback
import app.aurora.touch.TouchTheme
import app.aurora.touch.Prefs
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.silo.lounge.ShowTimes
import app.aurora.touch.PlayMarks
import app.aurora.touch.Roaming
import app.aurora.silo.MarkerSegment
import app.aurora.touch.failureText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * The player: Media3 with the FFmpeg sound decoder, as on the Fire TV, and Silo's playback session
 * from the shared core. The controls are the app's own ([PlayerControls]), in place of Media3's stock bar.
 */
class PlayerActivity : ComponentActivity() {

    companion object {
        private const val ID = "id"
        private const val TITLE = "title"
        private const val START = "start"
        private const val AUDIO = "audio"
        private const val SUBTITLE = "subtitle"
        private const val FILE = "file"
        private const val SHUFFLE = "shuffle"
        private const val CHANNEL = "channel"
        private const val INCOGNITO = "incognito"
        private const val PARKED = "parked"
        /** Seconds between progress reports, as the TV app sends them. */
        const val REPORT_EVERY_MS = 10_000L
        /** Buffering this long, with the player asked to play, brings the stall prompt. */
        const val STALL_MS = 12_000L
        /** Skip buttons and the skipped pill sit above the time bar whether the controls show or not:
         *  a button that moves as the controls hide lands a tap on the bar, which seeks. */
        val CLEAR_OF_BAR = 116.dp
        /** The same on a tablet, whose bars are taller. */
        val CLEAR_OF_BAR_BIG = 148.dp
        /** Kept on the device: films open across the screen, as the viewer last asked with "Full screen". */
        private const val LAID = "player.laid"
        /** The controls hide this long after the last touch while the film plays. */
        const val HIDE_MS = 4_000L
        const val STALLED = "The stream stopped loading. Try again opens it afresh where you are."
        const val NO_NEXT = "Couldn't ask your server for the next episode."
        private const val ART = "art"

        /** The sleep timer's choice "at the end of this one". */
        const val END = -1
        /** The player on screen or in its small window. */
        private var inFront: java.lang.ref.WeakReference<PlayerActivity>? = null

        /** Every part of [request] rides in the intent: a version picked by hand, a shuffle, a channel and incognito included. */
        fun intent(context: Context, title: String, request: PlayRequest, art: String? = null): Intent = Intent(context, PlayerActivity::class.java)
            .putExtra(ART, art)
            .putExtra(ID, request.contentId).putExtra(TITLE, title).putExtra(INCOGNITO, request.incognito)
            .apply {
                request.startAt?.let { putExtra(START, it) }
                request.audioTrackIndex?.let { putExtra(AUDIO, it) }
                request.subtitleTrackIndex?.let { putExtra(SUBTITLE, it) }
                request.fileId?.let { putExtra(FILE, it) }
                request.shuffleId?.let { putExtra(SHUFFLE, it) }
                request.channelId?.let { putExtra(CHANNEL, it) }
            }

        /** The request [intent] carried. */
        fun request(i: Intent): PlayRequest = PlayRequest(
            contentId = i.getStringExtra(ID).orEmpty(),
            startAt = if (i.hasExtra(START)) i.getDoubleExtra(START, 0.0) else null,
            audioTrackIndex = if (i.hasExtra(AUDIO)) i.getIntExtra(AUDIO, 0) else null,
            subtitleTrackIndex = if (i.hasExtra(SUBTITLE)) i.getIntExtra(SUBTITLE, 0) else null,
            fileId = i.getStringExtra(FILE),
            shuffleId = i.getStringExtra(SHUFFLE),
            channelId = i.getStringExtra(CHANNEL),
            incognito = i.getBooleanExtra(INCOGNITO, false),
        )

        /** The words over the picture: the series and episode for an episode, else the title. */
        fun heading(watch: Item?, fallback: String): String = when {
            watch == null -> fallback
            watch.isEpisode -> listOfNotNull(watch.seriesTitle, watch.episodeLabel, watch.title.takeIf { it.isNotBlank() }).joinToString("  ·  ")
            else -> watch.title
        }
    }

    /** The subtitles the viewer picked by hand. They hold through a fresh stream and into the next episode. */
    private data class TextWish(val off: Boolean = false, val language: String? = null, val label: String? = null, val newest: Boolean = false)

    private lateinit var player: ExoPlayer
    private lateinit var renderers: ShiftedText
    private val voices = Voices()
    private val sideText by lazy { SideText(graph.http) }
    /** Subtitle files beside the stream, the one on screen, and its lines. */
    private var side: List<SubtitleTrack> = emptyList()
    private var sideNow by mutableStateOf<SubtitleTrack?>(null)
    private var sideCues by mutableStateOf<List<Cue>>(emptyList())
    private var sideJob: Job? = null
    /** The files the server listed before a download, so the new one stands out. */
    private var sideBefore: Set<String> = emptySet()
    private var wish: TextWish? = null
    /** The series or film [wish] was made for. Another one starts with what was kept for it. */
    private var wishOf: String? = null
    /** The page after the end of a film. */
    private var finale by mutableStateOf<Finale?>(null)
    /** False once the server has said this is the last episode. */
    private var hasNext by mutableStateOf(true)
    /** The place among the film's own subtitles that the server chose, until the tracks are read. */
    private var chosenInside: Int? = null
    private var streamTracks: List<TrackChoice> = emptyList()
    private var delayMs by mutableStateOf(0)
    /** Subtitle timing belongs to one file of one title. The next one starts with its own. */
    private val delays = HashMap<String, Int>()
    /** The sound picked by hand. It holds for the whole series, and for this film through a fresh stream. */
    private var soundWish: SoundWish? = null
    /** The new stream's tracks are not read yet: the wish is still to be put on them. */
    private var soundWaits = false
    /** The size picked by hand and the film or series it is for. */
    private var sizeWish: Pair<String, String>? = null
    /** "Keep for all" in the Quality panel, read when the panel is drawn. */
    private var sizeForAll by mutableStateOf(false)
    private fun versions() = app.aurora.touch.VersionMemory(graph.keep, graph.store.profile?.id)
    private fun sizes() = app.aurora.touch.SizeMemory(graph.keep, graph.store.profile?.id)

    /** The size to ask for: the one picked for this film or series, else the one kept for all. Null is the setting. */
    private fun sizeFor(i: Item): String? {
        val all = QualityKept.read(graph.keep, graph.store.profile)
        sizeForAll = all != null
        return sizeWish?.takeIf { it.first == i.belongs() }?.second ?: sizes().of(i) ?: all
    }

    /** Auto lets go of what was picked, for this title and for all. */
    private fun sizePicked(label: String) {
        val i = watching ?: return
        val free = label == "auto"
        sizeWish = if (free) null else i.belongs() to label
        if (!request.leavesNoTrace) sizes().put(i, label.takeIf { !free })
        if (free) keepForAll(null) else if (sizeForAll) keepForAll(label)
    }

    private fun keepForAll(label: String?) { QualityKept.write(graph.keep, graph.store.profile, label); sizeForAll = label != null && label != "auto" }
    /** The stream in the player, for the Quality panel. Null for a title kept on this device. */
    private var streaming by mutableStateOf<StartedPlayback?>(null)
    /** Where the film stood before the last jump along the time bar, while "Back to" is offered. */
    private var wayBack by mutableStateOf<Long?>(null)
    private var wayBackJob: Job? = null
    /** Quick taps add up: how many, which way, and until when the next one counts. */
    private var jumps = 0
    private var jumpWay = 0
    private var jumpUntil = 0L
    /** The page this film grew out of, and the film's last picture on the way back into it. */
    private var stage: FilmStage? = null
    private var leaving by mutableStateOf(false)
    private var lastFrame by mutableStateOf<Pair<android.graphics.Bitmap, Rect>?>(null)
    /** The film lies across the screen because the viewer tapped Full screen, not because the device was turned. */
    private var laid by mutableStateOf(false)
    /** Asked for in this sitting: Back then stands the screen up again instead of leaving. */
    private var laidNow = false
    private var turning: android.view.OrientationEventListener? = null
    /** One touch of the picture, told at the first tap on this film. */
    private var hint by mutableStateOf<PictureTouches.Touch?>(null)
    private var hinted = false
    /** The episode that Next was tapped in, and the second it was left at, while the way back is offered. */
    private var cameFrom by mutableStateOf<Pair<String, PlayRequest>?>(null)
    private var surface: PlayerView? = null
    /** Seconds the server cut off the front of this stream. */
    private var offsetMs = 0L
    private var trick by mutableStateOf<Trickplay?>(null)
    private var faces by mutableStateOf<List<CastMember>>(emptyList())
    private var canFind by mutableStateOf(false)
    private var fileId: String? = null
    private var voicesOffered by mutableStateOf(true)
    /** The sleep timer: the choice as made, and the moment it ends on the phone's own clock. */
    private var sleep by mutableStateOf<Int?>(null)
    private var sleepAt = 0L
    private var sleepLeft by mutableStateOf<Long?>(null)
    private var slept by mutableStateOf(false)
    /**
     * The player's own lock, against small hands on the glass. It opens by holding Unlock, in Kids mode too: with a PIN
     * here a child alone with a film would have no way to stop it. What a child must not reach stands outside the player,
     * behind the grown-ups' door.
     */
    private var locked by mutableStateOf(false)
    private var small by mutableStateOf(false)
    private var level by mutableStateOf<Pair<Boolean, Float>?>(null)
    private var levelJob: Job? = null
    /** The speed to go back to when the finger lifts. */
    private var heldFrom: Float? = null
    private var mediaSession: MediaSession? = null
    private var session: PlaybackSession? = null
    /** Set while a title kept on this phone plays: no server and no stream, only the file. */
    private var local: LocalPlayback? = null
    private var reports: Job? = null
    private var title by mutableStateOf("")
    private var problem by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    /** The film's first picture is on screen. Until then its artwork stands there, and fades into it. */
    private var shown by mutableStateOf(false)
    private var art by mutableStateOf<String?>(null)
    /** Versions that failed on this phone, so the next one offered is another. */
    private val failedFiles = mutableSetOf<String>()
    private var triedOther = false
    private var chrome by mutableStateOf(true)
    private var panel by mutableStateOf<ChromePanel?>(null)
    private var fill by mutableStateOf(false)
    private var speed by mutableStateOf(1f)
    private var playing by mutableStateOf(false)
    private var buffering by mutableStateOf(false)
    /** What plays now, for the two lines at the top. */
    private var watching by mutableStateOf<Item?>(null)
    private var cues by mutableStateOf(CueGroup.EMPTY_TIME_ZERO)
    private var sound by mutableStateOf<List<TrackChoice>>(emptyList())
    private var subtitles by mutableStateOf<List<TrackChoice>>(emptyList())
    private var flash by mutableStateOf<String?>(null)
    private var flashJob: Job? = null
    /** Counts touches on the controls: each one starts the hide timer again. */
    private var touched by mutableStateOf(0)

    // Who is still there: the episodes that began by themselves since a hand was last on the player, and when that was.
    private var autoplays = 0
    private var touchedThen = 0
    private var handAt = android.os.SystemClock.elapsedRealtime()
    /** What would start next, while the player asks. */
    private var wondering by mutableStateOf<PlayRequest?>(null)
    private var chapters by mutableStateOf<List<Chapter>>(emptyList())
    /** The time bar and clock, read four times a second while the controls show. */
    private var clock by mutableStateOf(Triple(0L, 0L, 0L))
    private var nextUp by mutableStateOf<Item?>(null)
    /** The next episode, fetched once as the credits near. Null for a film or the last episode. */
    private var next: Item? = null
    private var nextAsked = false
    /** The server gave no answer about the next episode. */
    private var nextLost by mutableStateOf(false)
    private var nextDismissed by mutableStateOf(false)
    private var countLeft by mutableStateOf<Int?>(null)
    /** True once the file has played to its end. */
    private var over by mutableStateOf(false)
    private var marks: PlayMarks? = null
    private var skip by mutableStateOf<MarkerSegment?>(null)
    private var undo by mutableStateOf<MarkerSegment?>(null)
    private var watcher: Job? = null
    private var request = PlayRequest("")
    /** When the player started waiting for data with play asked for; 0 while it plays or pauses. */
    private var bufferingSince = 0L
    // The stream as FilmLoad and the stall watch see it. The player outlives one film, so both are asked for each time.
    private val allocator = DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE)
    private val meter = LinkMeter()
    @Volatile private var needKbps: Int? = null
    private var jumpedAt: Long? = null
    private var readAgain = 0
    private lateinit var index: KeptFilm
    private lateinit var firstSound: FirstSound
    /** The request whose stream the player holds. */
    private var loaded: PlayRequest? = null
    /** Set while the app is out of sight: the stream went back to Silo, this reopens it at the same second. */
    private var parked: PlayRequest? = null
    /** The viewer left the app. Not the same as "not started yet": a file on this phone is ready before [onStart]. */
    private var away = false
    /** The film was meant to play when the viewer left, and when that was. */
    private var playedAway = false
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false
        }
        stage = if (savedInstanceState == null) FilmStage.take() else null
        if (graph.keep[LAID] != null) { laid = true; if (!onTablet) requestedOrientation = SIDEWAYS; watchTurns() }
        // Android may rebuild the player first, with no page before it: whose app it is, and Kids mode, are read here then.
        app.aurora.touch.KidsMode.ready(graph)
        // The device goes to a child while a film plays in the small window: the film goes.
        lifecycleScope.launch { androidx.compose.runtime.snapshotFlow { app.aurora.touch.KidsMode.on }.drop(1).collect { if (it) finish() } }
        title = intent.getStringExtra(TITLE).orEmpty()
        art = intent.getStringExtra(ART)
        fill = Prefs.pictureFit == "fill"
        // One film at a time: a small window still open gives way to the title just chosen.
        inFront?.get()?.takeIf { it !== this }?.finish()
        inFront = java.lang.ref.WeakReference(this)

        renderers = ShiftedText(this)
            // The FFmpeg decoder comes after the phone's own, for TrueHD, DTS and other sound the phone cannot decode.
            .apply { setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON); setEnableDecoderFallback(true) }
        // The buffer fits the memory this device gives the app and the film's own bitrate, as on the TV.
        val most = Runtime.getRuntime().maxMemory()
        val behind = BufferBudget.behindMs(most)
        val load = FilmLoad(allocator, BufferBudget.bytes(most), behind, room = { allocator.totalBytesAllocated < BufferBudget.cap(most) },
            windowMs = { BufferBudget.windowMs(BufferBudget.bytes(most, needKbps, behind), needKbps) }, needKbps = { needKbps }, linkKbps = meter::kbps)
        index = KeptFilm(IndexShelf.of(this))
        firstSound = FirstSound(this)
        player = ExoPlayer.Builder(this, renderers)
            .setLoadControl(load)
            .setTrackSelector(firstSound)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, ChunkedSource.Factory(KeptSource.Factory(OkHttpDataSource.Factory(graph.http).setTransferListener(meter), index)))))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true) // headphones out: pause, as every phone player does
            // Without this Wi-Fi may doze between two readings, with the screen on and a film running.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            // The profile's own intervals, as Silo keeps them for every device.
            .setSeekBackIncrementMs(Roaming.skipBack * 1000L).setSeekForwardIncrementMs(Roaming.skipForward * 1000L)
            .build()
        mediaSession = runCatching { MediaSession.Builder(this, player).setId(BuildConfig.BRAND_KEY + "-phone").setCallback(ListenButtons.callback { extras.jump(it) }).build() }.getOrNull()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) { loading = false; lineTries = 0 }
                buffering = state == Player.STATE_BUFFERING
                pictures()
                if (state == Player.STATE_ENDED) ended()
            }
            override fun onRenderedFirstFrame() { shown = true; index.shown(); PhonePulse.picture(); meter.kbps()?.let { PhonePulse.lineKbps = it } }
            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) jumpedAt = android.os.SystemClock.elapsedRealtime()
            }
            override fun onCues(cueGroup: CueGroup) { cues = cueGroup }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; if (isPlaying) { slept = false; if (wondering != null) { wondering = null; hand() } }; offerSmallWindow() }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { if (Prefs.louderVoices) voicesOffered = voices.set(audioSessionId, true) }
            override fun onVideoSizeChanged(videoSize: VideoSize) { offerSmallWindow() }
            override fun onTracksChanged(tracks: Tracks) { readTracks(tracks) }
            override fun onPlayerError(error: PlaybackException) {
                // The kept index belongs to an older file, or does not read: once more, all of it from the server.
                if (generateSequence<Throwable>(error) { it.cause }.any { it is IndexGone } || (index.onKept && error.errorCode in 3000..3999)) {
                    index.forget()
                    val at = player.currentPosition
                    player.stop(); player.seekTo(at); player.prepare()
                    return
                }
                if (PlayerWords.lineGone(error.errorCode) && local == null && player.playWhenReady && !away) { loading = false; waitForLine() }
                else if (!anotherWay(error)) { problem = PlayerWords.stopped(error.errorCode, device, watching?.isEpisode == true); loading = false }
            }
            // Paused by hand, by headphones or by a call while it waits: then it does not start by itself.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (!playWhenReady) letLineGo(); pictures() }
        })

        if (Prefs.louderVoices) voicesOffered = voices.set(player.audioSessionId, true)

        setContent {
            TouchTheme(stage = true) { androidx.compose.runtime.CompositionLocalProvider(LocalFilmLight provides rememberFilmLight(panel != null || nextUp != null || undo != null || wayBack != null || level != null) { surface?.videoSurfaceView as? android.view.SurfaceView }) {
                BackHandler {
                    when {
                        locked -> show("Locked. Hold Unlock first")
                        leaving -> Unit
                        panel == ChromePanel.Look || panel == ChromePanel.Timing || panel == ChromePanel.Find -> panel = ChromePanel.Tracks
                        panel != null -> panel = null
                        extras.listening -> extras.leaveListen()
                        laidNow -> lay(false)
                        else -> leave()
                    }
                }
                Screen()
            } }
        }
        // Android ended the app out of sight and has now rebuilt this screen: come back paused where the
        // viewer left, not from the start of what the intent asked for.
        val restored = savedInstanceState?.getBundle(PARKED)?.let { request(Intent().putExtras(it)) }
        if (restored != null) open(restored, play = false) else open(request(intent))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        (parked ?: request.takeIf { local != null }?.copy(startAt = null)?.takeIf { loaded == request })?.let { r -> intent(this, title, r).extras?.let { outState.putBundle(PARKED, it) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        art = intent.getStringExtra(ART); stage = null; FilmStage.take()
        failedFiles.clear()
        open(request(intent))
    }

    /** The wait for a connection that dropped, and how often the server was asked in vain since. */
    private var line: Job? = null
    private var lineTries = 0

    /**
     * The connection is gone while a film was asked for: it goes on at the same second when it is back. Who pauses,
     * leaves, closes or opens something else ends the wait. A stall ([stalled]) may still mend itself, so there only a new connection counts.
     */
    private fun waitForLine(stalled: Boolean = false) {
        line?.cancel()
        if (!stalled) problem = PlayerWords.goesOn(watching?.isEpisode == true)
        line = lifecycleScope.launch {
            val pause = if (stalled) null else LineBack.pause(lineTries)
            if (LineBack.wait(this@PlayerActivity, pause)) lineTries = 0 else lineTries++
            line = null
            if (!away && !leaving && !isFinishing) again()
        }
    }

    /** Ends the wait, and the words that promised it. */
    private fun letLineGo() {
        if (line == null) return
        line?.cancel(); line = null; lineTries = 0
        if (problem != null && problem != STALLED) problem = PlayerWords.stopped(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, device, watching?.isEpisode == true)
    }

    /** Starts a Silo session for [req] and hands its stream to the player. */
    private fun open(req: PlayRequest, play: Boolean = true, byItself: Boolean = false) {
        line?.cancel(); line = null
        if (!byItself) lineTries = 0
        if (req.contentId != request.contentId) { shown = false; if (watching != null) art = null; failedFiles.clear() }
        problem = null; loading = true; nextLost = false; triedOther = false; nextUp = null; next = null; nextAsked = false; nextDismissed = false; countLeft = null; over = false; hasNext = true
        if (finale != null) { finale = null; surface?.keepScreenOn = true; window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        skip = null; undo = null; marks = null; request = req; bufferingSince = 0L; slept = false; wondering = null
        hideSide(); side = emptyList(); chosenInside = null; trick = null; fileId = null; streaming = null; dropWayBack(); cameFrom = null
        // The tap on Play, or the end of the episode before. A stream opened again in the middle is neither.
        val anew = req.contentId != loaded?.contentId
        if (anew) PhonePulse.asked(next = loaded != null) else PhonePulse.nothing()
        // Taken before anything else happens. What was opened ahead for another episode, or with other choices, is given back.
        val coming = ahead.claim(wanting(req))
        lifecycleScope.launch {
            closeSession()
            val profile = graph.store.profile
            if (profile == null) { coming?.let(ahead::giveBack); problem = "Choose a profile first."; loading = false; return@launch }
            if (openLocal(req, play)) { coming?.let(ahead::giveBack); return@launch }
            try {
                val ready = coming?.let { ahead.await(it) }?.also { it.pressed(); session = it }
                val st = ready?.started ?: ask(req, profile) { session = it }
                title = heading(st.watch, title)
                watching = st.watch
                if (art == null) art = graph.catalog.imageUrl(st.watch.seriesBackdropUrl ?: st.watch.backdropUrl)
                load(req, st, play)
            } catch (e: PlaybackUnavailable) {
                problem = e.message; loading = false
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                loading = false
                if (play && !away && e is app.aurora.silo.SiloException && e.isOffline) waitForLine() else problem = failureText(e)
            }
        }
    }

    /** Asks Silo for the stream of [req]. [opening] gets the session before the server is asked, so it is closed whatever happens. */
    private suspend fun ask(req: PlayRequest, profile: app.aurora.silo.Profile, opening: (PlaybackSession) -> Unit): StartedPlayback {
        val i = graph.silo.watch(req.contentId)
        if (!app.aurora.touch.KidsMode.allows(graph, i)) throw PlaybackUnavailable(app.aurora.touch.KidsMode.NOT_HERE)
        // The version picked for this title before is played again, from wherever it is started.
        val asked = if (req.fileId == null) versions().of(i)?.let { req.copy(fileId = it) } ?: req else req
        val size = sizeFor(i)?.let { profile.copy(qualityPreference = it) } ?: profile
        val s = PlaybackSession(graph.silo, graph.silo, PhoneCapabilities.measure(this@PlayerActivity, BuildConfig.VERSION_NAME), size)
        opening(s)
        return s.start(wishFor(i)?.ask(asked, i, s.device, size.qualityPreference) ?: asked, i)
    }

    /** The choices a stream is asked for with. One opened ahead is used only while all of them still hold. */
    private data class Wanted(val req: PlayRequest, val with: List<Any?>)
    private fun wanting(r: PlayRequest) = Wanted(r, listOf(graph.store.profile, sizeWish, soundWish, app.aurora.touch.KidsMode.on))
    /** The next episode's stream, opened while this one's credits run. It lives on after the screen: a stream still opening then has to be closed. */
    private val ahead = Ahead<Wanted, PlaybackSession>(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main.immediate)) { s ->
        graph.scope.launch { withTimeoutOrNull(5_000) { runCatching { s.stop(s.started.playerStartSeconds, true) } } }
    }
    private var aheadJob: Job? = null

    /**
     * The card counts down to [n]: its stream is opened now and its index read, beside the last minute of this one. Only
     * for an episode which starts by itself, from its beginning, with film enough in hand and no other screen playing.
     */
    private fun openAhead(n: Item) {
        aheadJob?.cancel()
        aheadJob = lifecycleScope.launch {
            val profile = graph.store.profile ?: return@launch
            val r = nextRequest(n)
            fun due() = nextUp === n && !nextDismissed && sleep != END && !away && !leaving && !over
            fun calm() = player.playbackState == Player.STATE_READY && Ahead.calm(player.totalBufferedDuration, (player.duration - player.currentPosition).coerceAtLeast(0))
            if (local != null || streaming?.plan?.delivery != SoundPick.ORIGINAL || request.channelId != null || request.shuffleId != null || graph.demo || !Ahead.fresh(n.resumeSeconds)) return@launch
            if (graph.offline.find(n.id) != null) return@launch
            while (due() && !calm()) delay(250)
            if (!due() || asksFirst() || graph.silo.activeStreams().size > 1 || !due()) return@launch
            ahead.open(wanting(r)) {
                var s: PlaybackSession? = null
                val st = try { ask(r, profile) { s = it } } catch (e: Throwable) { s?.takeIf { it.isStarted }?.let { o -> graph.scope.launch { runCatching { o.stop(o.started.playerStartSeconds, true) } } }; throw e }
                if (st.plan.delivery == SoundPick.ORIGINAL && !r.leavesNoTrace) CueTrim.key(graph.store.server, st.playing)?.let { key ->
                    graph.scope.launch { app.aurora.stream.WarmIndex(applicationContext, IndexShelf.of(applicationContext), OkHttpDataSource.Factory(graph.http)).read(Uri.parse(st.url), key) }
                }
                s
            }
            val until = android.os.SystemClock.elapsedRealtime() + Ahead.KEEP_MS
            while (due() && android.os.SystemClock.elapsedRealtime() < until) delay(250)
            // At the end of the file the next one starts in the same moment, or the player asks whether to go on.
            if (over && nextUp === n && !nextDismissed && !away) delay(1_500)
            ahead.drop()
        }
    }

    /** True while the film has run dry. Posters and previews then leave it the whole line. */
    private fun pictures() { app.aurora.stream.FilmFirst.waiting = shown && local == null && player.playWhenReady && player.playbackState == Player.STATE_BUFFERING }

    /** Plays the copy on this phone when there is one: it needs no server and takes none of the account's streams. */
    private suspend fun openLocal(req: PlayRequest, play: Boolean): Boolean {
        // A channel and a shuffle live on the server. A version picked by hand plays from here only when it is this one.
        if (req.channelId != null || req.shuffleId != null || graph.demo) return false
        val found = withContext(Dispatchers.IO) { graph.offline.open(req.contentId) } ?: return false
        if (req.fileId != null && req.fileId != found.download.fileId) return false
        // Every way to a file on this device ends here, so the age check stands here. With a server in reach the server's own copy is judged by what the server says.
        if (!app.aurora.touch.KidsMode.allows(found.download)) {
            if (graph.offline.reach() != Net.None) return false
            problem = app.aurora.touch.KidsMode.NOT_HERE; loading = false
            return true
        }
        // Another device may have gone further since: the server's place counts when it answers in good time.
        val copy = if (req.startAt != null || graph.offline.reach() == Net.None) found else {
            withTimeoutOrNull(2_500) { runCatching { graph.silo.item(req.contentId) }.getOrNull() }?.let { graph.offline.place(found.download, it.resumeSeconds, it.played) }
            withContext(Dispatchers.IO) { graph.offline.open(req.contentId) } ?: found
        }
        val st = req.startAt?.let { copy.started.copy(playerStartSeconds = it) } ?: copy.started
        local = copy
        title = heading(st.watch, title)
        watching = st.watch
        val want = app.aurora.touch.OfflineTracks.wanted(st.playing.audioTracks, Roaming.audioLanguage, Roaming.subtitleMode, Roaming.subtitleLanguage)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .apply { want.audio?.let { setPreferredAudioLanguage(it) } }.setPreferredTextLanguage(want.text)
            .setIgnoredTextSelectionFlags(if (want.text == null) C.SELECTION_FLAG_DEFAULT else 0).build()
        load(req, st, play)
        return true
    }

    private fun mediaItem(st: StartedPlayback): MediaItem {
        val here = local ?: return MediaItem.Builder().setUri(st.url)
            .apply { if (st.plan.stream.protocol.contains("hls") || st.url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
        return MediaItem.Builder().setUri(Uri.fromFile(File(here.file))).setSubtitleConfigurations(here.subtitles.mapNotNull { s ->
            val mime = LocalTracks.mime(s.about.format) ?: return@mapNotNull null
            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(File(s.path))).setMimeType(mime).setLanguage(s.about.language.ifBlank { null }).setLabel(s.about.title?.ifBlank { null })
                .setSelectionFlags(if (s.about.forced) C.SELECTION_FLAG_FORCED else 0).setRoleFlags(if (s.about.hearingImpaired) C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND else 0).build()
        }).build()
    }

    private fun load(req: PlayRequest, st: StartedPlayback, play: Boolean = true) {
        val item = mediaItem(st)
        needKbps = st.plan.deliveredKbps.takeIf { local == null }
        meter.reset(); readAgain = 0; jumpedAt = null
        val from = (PlayMarks.startSeconds(req, st) * 1000).toLong().coerceAtLeast(0)
        val file = local == null && st.plan.delivery == SoundPick.ORIGINAL
        index.begin(if (file) Uri.parse(st.url) else null, if (file && !req.leavesNoTrace) CueTrim.key(graph.store.server, st.playing) else null, from)
        val sound = wishFor(st.watch)
        firstSound.choose = sound?.let { w -> { tracks -> w.match(tracks.map(::heard)) } }
        player.setMediaItem(item, from)
        loaded = req
        marks = PlayMarks(st)
        lifecycleScope.launch { app.aurora.touch.crowdMarksFor(graph, st)?.let { if (loaded == req) marks = it } }
        chapters = st.playing.chapters.filter { it.end > it.start || it.start > 0 }.sortedBy { it.start }
        offsetMs = (st.plan.timeline.offsetSeconds * 1000).toLong()
        streaming = st.takeIf { local == null }
        soundWish = sound
        soundWaits = soundWish != null
        timingKey = delayKey(st)
        timing(delays[delayKey(st)] ?: texts().time(delayKey(st)) ?: 0)
        if (wishOf != st.watch.belongs()) {
            val switchedOff = wish?.off == true
            wishOf = st.watch.belongs()
            wish = texts().of(st.watch)?.let { TextWish(off = it.off, language = it.language, label = it.label) }
            // Off was for the title before this one.
            if (switchedOff && wish == null) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        }
        startSubtitles(st)
        around(st)
        player.prepare()
        player.playWhenReady = play && !away
        // It came while the viewer was elsewhere: whether it plays is settled on the way back.
        if (away) playedAway = play
        reports?.cancel()
        reports = lifecycleScope.launch {
            while (isActive) {
                delay(REPORT_EVERY_MS)
                if (local != null) { if (player.isPlaying) note(); continue }
                val s = session ?: break
                if (s.report(player.currentPosition / 1000.0, !player.isPlaying) == ReportOutcome.Ended) break
            }
        }
        lifecycleScope.launch { runCatching { session?.firstFrame(null) } }
        watcher?.cancel()
        watcher = lifecycleScope.launch { while (isActive) { delay(500); watch() } }
        // The viewer left while the stream was starting: give it straight back.
        if (away) park()
    }

    private fun delayKey(st: StartedPlayback) = st.watch.id + "/" + st.playing.fileId
    /** The file in the player, by the name its timing is kept under. */
    private var timingKey: String? = null
    private fun timing(ms: Int) { delayMs = ms; renderers.textDelayMs = ms }

    /** Twice a second: the Skip button, skips the profile asked for, and the Next Up card. */
    private fun watch() {
        watchStall()
        watchSleep()
        extras.tick()
        val m = marks ?: return
        val pos = player.currentPosition / 1000.0
        val seg = m.skipAt(pos)
        if (seg != null && m.skipsItself(seg)) {
            player.seekTo((seg.end * 1000).toLong()); undo = seg; skip = null
            lifecycleScope.launch { delay(PlayMarks.UNDO_SECONDS * 1000L); if (undo === seg) undo = null }
        } else skip = seg
        val dur = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { it / 1000.0 } ?: return
        if (!m.nextOpens(pos, dur)) {
            // Seeking back out of the credits takes the card away, and it may come again.
            if (nextUp != null && !over) { nextUp = null; countLeft = null; nextDismissed = false }
            return
        }
        if (!nextAsked) {
            nextAsked = true
            lifecycleScope.launch {
                // Asked again a few times: the end of the episode is minutes off, and one lost answer is no last episode.
                for (wait in listOf(0L, 5_000L, 15_000L)) { delay(wait); if (lookForNext()) break }
                offerNext()
            }
        } else offerNext()
    }

    /**
     * A stream that stops sending data leaves Media3 buffering for good. After [STALL_MS] the viewer
     * gets the choice the TV app gives: Try again, which opens a fresh session where they were, or Close.
     * The prompt goes again by itself if the data comes back.
     */
    private fun watchStall() {
        val waiting = player.playbackState == Player.STATE_BUFFERING && player.playWhenReady
        val now = android.os.SystemClock.elapsedRealtime()
        when {
            !waiting -> { bufferingSince = 0L; if (player.playbackState == Player.STATE_READY) readAgain = 0; if (problem == STALLED && player.playbackState == Player.STATE_READY) { problem = null; line?.cancel(); line = null } }
            bufferingSince == 0L -> bufferingSince = now
            // The film's own file and a dead connection: read on from here on a fresh one, before the viewer is asked.
            shown && problem == null && DeadLine.due(now - bufferingSince, readAgain, meter.msSinceLastByte(), streaming?.plan?.delivery == "original_http", jumpedAt?.let { now - it }) -> {
                readAgain++
                val at = player.currentPosition
                player.stop(); player.seekTo(at); player.prepare()
            }
            problem == null && now - bufferingSince >= STALL_MS -> { problem = STALLED; loading = false; waitForLine(stalled = true) }
        }
    }

    /**
     * The file failed here: a decoder, the container or the sound. Silo is asked for another route to the
     * same second, such as a stream it makes itself, before the viewer hears of it. A dropped connection
     * is no such fault.
     */
    private fun anotherWay(e: PlaybackException): Boolean {
        val s = session ?: return false
        val kind = PlayerWords.kind(e.errorCode) ?: return false
        if (triedOther || !s.canRecover) return false
        triedOther = true; loading = true
        val at = player.currentPosition / 1000.0
        val req = request
        lifecycleScope.launch {
            val st = try { s.recover(at, kind, e.errorCodeName) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (x: Throwable) { null }
            if (session !== s || request != req) return@launch
            if (st == null) { problem = PlayerWords.stopped(e.errorCode, device, watching?.isEpisode == true); loading = false }
            else load(req.copy(startAt = at), st)
        }
        return true
    }

    /** Another version of this film on the server, not tried yet. */
    private fun otherFile(): String? {
        if (local != null) return null
        val all = watching?.versions.orEmpty()
        val now = fileId ?: request.fileId
        return all.firstOrNull { it.fileId != now && it.fileId !in failedFiles }?.fileId
    }

    private fun playOtherFile() {
        val to = otherFile() ?: return
        (fileId ?: request.fileId)?.let { failedFiles += it }
        val at = player.currentPosition.takeIf { it > 0 && loaded == request }?.let { it / 1000.0 }
        open(request.copy(fileId = to, startAt = at ?: request.startAt))
    }

    /** The stream does not keep up: asks Silo for a smaller one at the same second. */
    private fun lighter() {
        val s = session ?: return
        val at = player.currentPosition / 1000.0
        val req = request
        problem = null; loading = true; bufferingSince = 0L
        lifecycleScope.launch {
            val r = try { s.lower(at, null) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (x: Throwable) { null }
            if (session !== s || request != req) return@launch
            if (r is app.aurora.silo.QualityChange.Lowered) { show("Lower quality from here", 2_500); load(req.copy(startAt = at), r.started) }
            else { loading = false; problem = "Your server has nothing smaller to send. Try again opens the stream afresh." }
        }
    }

    /** Opens the stream again where it was: the same title, version, tracks and incognito choice. */
    private fun retry() = open(here())

    /** The same, asked by no one: the connection is back, or it is time to look. */
    private fun again() = open(here(), byItself = true)

    /** What plays, from the second it is at. */
    private fun here(): PlayRequest {
        // The player's place counts only once this request's stream is in it; a start that failed leaves the last one there.
        val at = player.currentPosition.takeIf { it > 0 && loaded == request }?.let { it / 1000.0 }
        return request.copy(startAt = at ?: request.startAt)
    }

    /** Shows the Next Up card once, with the countdown this device asks for. */
    private fun offerNext() {
        val n = next ?: return
        // The viewer asked to stop at the end of this one.
        if (nextUp != null || nextDismissed || sleep == END) return
        nextUp = n
        val seconds = PlayMarks.countdown() ?: return
        countLeft = seconds
        openAhead(n)
        lifecycleScope.launch {
            while (nextUp === n && !nextDismissed) {
                val left = countLeft ?: break
                if (sleep == END) { nextUp = null; countLeft = null; break }
                if (left <= 0) { onward(n); break }
                delay(1000)
                if (player.isPlaying || over) countLeft = left - 1
            }
        }
    }

    private fun hand() { autoplays = 0; touchedThen = touched; handAt = android.os.SystemClock.elapsedRealtime() }

    override fun onUserInteraction() { super.onUserInteraction(); hand() }

    /** True when the next one would not start by itself: the player asks "Still watching?" first. */
    private fun asksFirst() = touched == touchedThen &&
        app.aurora.silo.lounge.StillWatching.ask(autoplays, android.os.SystemClock.elapsedRealtime() - handAt, app.aurora.touch.STILL_HOURS, Prefs.stillEpisodes)

    /** The next one by itself. After some that nobody touched it asks first, by the TV's own rule: a series does not play on for an empty room. */
    private fun onward(n: Item) {
        if (touched != touchedThen) hand()
        if (!asksFirst()) { autoplays++; goOn(nextRequest(n)); return }
        wondering = nextRequest(n); chrome = false; panel = null; nextUp = null; countLeft = null
        player.pause()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (local != null) note()
    }

    /** The next episode, from where it was left when half seen. It is kept out of the history when this one is. */
    private fun nextRequest(n: Item) = PlayRequest(n.id, startAt = NextEpisode.start(n), incognito = request.incognito)

    /** The next episode: one on this phone first, so a train ride goes on; else the server's, when it is in reach. */
    private suspend fun findNext(): Item? {
        local?.let { l ->
            graph.offline.after(l.download)?.let { d -> withContext(Dispatchers.IO) { graph.offline.open(d.itemId) } }?.let { return it.started.watch }
            if (graph.offline.reach() == Net.None) return null
            return withTimeoutOrNull(5_000) { graph.silo.findEpisodeAfter(l.started.watch) }
        }
        return watching?.takeIf { session != null }?.let { graph.silo.findEpisodeAfter(it) }
    }

    /** Asks for the next episode. False when the server gave no answer, which the end of the episode then says. */
    private suspend fun lookForNext(): Boolean {
        val asked = request
        val found = try { findNext()?.takeIf { local?.let { l -> graph.offline.find(it.id)?.let(app.aurora.touch.KidsMode::allows) } == true || app.aurora.touch.KidsMode.allows(graph, it) } } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (e: Throwable) { if (asked == request) nextLost = true; return false }
        if (asked != request) return true
        next = found; nextLost = false; nextAsked = true; hasNext = found != null
        return true
    }

    /** Writes down how far a title on this phone got, and sends it up when the server is in reach. */
    private fun note(last: Boolean = false) {
        val l = local ?: return
        // The request of the file in the player: on the way to the next episode [request] is the new one already.
        val of = loaded?.takeIf { it.contentId == l.download.itemId } ?: return
        if (of.leavesNoTrace) return
        val at = player.currentPosition / 1000.0
        val length = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { it / 1000.0 } ?: 0.0
        graph.scope.launch {
            runCatching { graph.offline.watched(l.download.key, at, length) }
            if (last) runCatching { graph.offline.closed(l.download.key) }
        }
    }

    /**
     * The end of a film closes the player; the end of an episode offers the next. Someone who asked for
     * the credits has the card again, without a countdown: the next episode waits for a tap.
     */
    private fun ended() {
        over = true
        if (session == null && local == null) return
        if (sleep == END) { fallAsleep(); return }
        lifecycleScope.launch {
            if (next == null && (!nextAsked || nextLost)) lookForNext()
            val n = next
            when {
                n == null && nextLost -> { problem = NO_NEXT; loading = false }
                // In the small window, in a channel and in a shuffle there is no page to show.
                n == null -> if (small || away || request.channelId != null || request.shuffleId != null) leave() else showEnd()
                EpisodeEnd.playsOn(nextDismissed, PlayMarks.countdown()) -> onward(n)
                else -> { nextDismissed = false; nextUp = n; countLeft = null }
            }
        }
    }

    /** The page after the end. It stands at once; what the saga goes on with and what is like it come when the server answers. */
    private suspend fun showEnd() {
        val w = watching ?: return leave()
        val asked = request
        val online = graph.offline.reach() != Net.None
        chrome = false; panel = null; locked = false
        surface?.keepScreenOn = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val end = Finale(w.seriesTitle?.takeIf { w.isEpisode } ?: w.title, w.userRating.takeIf { !w.isEpisode }, rates = online && !request.leavesNoTrace && !app.aurora.touch.KidsMode.on, picture = art, logo = w.logoUrl)
        finale = end
        if (!online) return
        val next = if (w.isEpisode) null else withTimeoutOrNull(5_000) { runCatching { graph.catalog.boxSet(w.id) }.getOrNull() }?.after(w.id)
        val more = withTimeoutOrNull(5_000) { runCatching { graph.catalog.moreLikeThis(w.belongs()) }.getOrNull() }.orEmpty()
        if (asked == request) finale = finale?.copy(next = next, more = more.filter { it.id != next?.id && !it.played }.take(3))
    }

    private fun rate(t: app.aurora.touch.Thumb?) {
        val w = watching ?: return
        val before = finale?.rating
        finale = finale?.copy(rating = t?.score)
        lifecycleScope.launch {
            runCatching { graph.catalog.setRating(w.belongs(), t?.score); app.aurora.touch.library.Books.forget() }.onFailure { finale = finale?.copy(rating = before); show("Couldn’t save that. Try again.", 2_500) }
        }
    }

    /** Tells Silo the stream is over, even when the screen is already gone. The account's stream count depends on it. */
    private suspend fun closeSession() {
        if (local != null) { note(last = true); local = null; reports?.cancel(); watcher?.cancel() }
        val s = session ?: return
        session = null
        reports?.cancel()
        watcher?.cancel()
        if (!s.isStarted) return
        val at = player.currentPosition / 1000.0
        val paused = !player.isPlaying
        withContext(NonCancellable) { withTimeoutOrNull(3_000) { runCatching { s.stop(at, paused) } } }
    }

    override fun onStart() {
        super.onStart()
        away = false; extras.seen()
        val plays = ComingBack.playsOn(playedAway, android.os.SystemClock.elapsedRealtime() - leftAt)
        playedAway = false
        val r = parked
        parked = null
        // The film's artwork stands there until its frame is back, as at the start.
        if (r != null) { shown = false; open(r, play = plays) }
        else if (plays && loaded != null && problem == null) player.play()
    }

    /**
     * Leaving the app pauses the film and gives its stream back to Silo, as the TV app does. Android
     * may end an app out of sight at any moment, without a word to it, and a stream left open counts
     * against the account's few streams at once until Silo times it out. Coming back opens a fresh
     * stream at the same second. It plays on after less than a minute, and waits after more. In listen
     * mode alone the sound plays on: see PlayerPlaces.kt.
     */
    override fun onStop() {
        super.onStop()
        if (!leaving && extras.staysOn()) return
        away = true; PhonePulse.nothing()
        // Asked to play and not at its end. Playing in the small window counts, a sleep timer that ran out does not.
        playedAway = !over && (line != null || player.playWhenReady && problem == null)
        leftAt = android.os.SystemClock.elapsedRealtime()
        // A lock outlives a look at another app: who locked it for a child finds it locked. The small window has no lock to undo.
        if (small || leaving) locked = false
        if (leaving) finish()
        // Nothing starts out of sight. Back in time, it is asked for again.
        val waited = line != null
        letLineGo()
        player.pause()
        // A file on this phone holds no stream: it stays in the player, and only its place is written down.
        if (local != null) note() else park()
        if (waited && parked == null) parked = here()
    }

    /** Closes the stream and keeps the request, the second and the chosen languages for [onStart]. */
    private fun park() {
        val s = session ?: return
        if (!s.isStarted) return // still starting: load() parks it once it is in
        // Read the player here, on the main thread: Media3 throws when a background thread asks.
        val at = player.currentPosition / 1000.0
        parked = if (loaded == request && at > 0) request.copy(startAt = at) else request
        keepLanguages()
        session = null
        reports?.cancel()
        watcher?.cancel()
        graph.scope.launch { withTimeoutOrNull(5_000) { runCatching { s.stop(at, true) } } }
    }

    /**
     * A track picked in the player's menu is tied to this stream's tracks; the reopened stream has new
     * ones. Its languages carry over instead, so French stays French.
     */
    private fun keepLanguages() {
        fun picked(type: Int) = player.currentTracks.groups.firstOrNull { it.type == type && it.isSelected }
            ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it).language } }
        val sound = picked(C.TRACK_TYPE_AUDIO)
        val text = picked(C.TRACK_TYPE_TEXT)
        // A choice made in the sheet, a file beside the stream included, is held in [wish] and is found again there.
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .clearOverrides()
            .apply { if (sound != null) setPreferredAudioLanguage(sound) }
            .setPreferredTextLanguage(text) // none shown: none preferred
            .build()
    }

    override fun onDestroy() {
        extras.close()
        val s = session
        session = null
        reports?.cancel()
        if (local != null) { note(last = true); local = null }
        if (s != null && s.isStarted) {
            val at = player.currentPosition / 1000.0
            graph.scope.launch { withTimeoutOrNull(5_000) { runCatching { s.stop(at, true) } }; graph.playbackEnded() }
        } else graph.playbackEnded()
        if (inFront?.get() === this) inFront = null
        turning?.disable()
        voices.release()
        ahead.drop()
        app.aurora.stream.FilmFirst.waiting = false
        mediaSession?.release()
        player.release()
        super.onDestroy()
    }

    /** Moments, Find a line, the lamps of the room and listen mode. All of it lives in PlayerPlaces.kt; this lends it the player. */
    private val extras by lazy { PlayerExtras(this, graph, ExtrasHost(
        player = { player }, item = { watching }, incognito = { request.incognito }, offsetMs = { offsetMs }, seekTo = { actions.seekTo(it) }, say = { show(it, 2_000) },
        side = { side }, shown = { sideNow }, kept = { local?.subtitles?.map { it.path }.orEmpty() }, over = { over },
        inCredits = { marks?.inCredits(player.currentPosition / 1000.0) == true }, hasNext = { watching?.isEpisode == true && hasNext }, sleepAtEnd = { sleep == END }, asksStill = { wondering != null }, waits = { slept || wondering != null || problem != null },
        park = { letLineGo(); player.pause(); if (local != null) note() else park(); away = true; playedAway = false; leftAt = android.os.SystemClock.elapsedRealtime() },
        session = { mediaSession }, panel = { panel = it },
        keepOn = { on -> surface?.keepScreenOn = on; if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) },
        small = { offerSmallWindow() },
    )) }

    /** The player's buttons. Each touch starts the hide timer again. */
    private val actions = ChromeActions(
        close = { leave() },
        playPause = {
            touched++
            if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() }
        },
        back = { jump(-1) },
        forward = { jump(1) },
        seekTo = { ms ->
            touched++
            val at = ms.coerceIn(0, player.duration.takeIf { d -> d > 0 } ?: Long.MAX_VALUE)
            offerWayBack(player.currentPosition, at)
            player.seekTo(at)
            clock = clock.copy(first = at) // now, not at the next read: the thumb would jump back for a moment
        },
        setFill = { f ->
            touched++
            fill = f
            Prefs.choosePictureFit(if (f) "fill" else "fit")
            show(if (f) "Filling the screen" else "Showing the whole picture")
        },
        setSpeed = { v -> touched++; speed = v; player.setPlaybackSpeed(v); show(if (v == 1f) "Normal speed" else "Speed ${speedText(v)}") },
        lay = { on -> lay(on) },
        next = { touched++; playNext() },
        poke = { touched++ },
        subtitles = { touched++; listSubtitles(); if (!LastSubtitles.turn(subtitles, Roaming.subtitleLanguage)) show("No subtitles in this file") },
        lock = { locked = true; chrome = false; panel = null },
        smallWindow = { goSmall() },
        level = { left, by -> setLevel(left, by) },
        levelDone = { levelJob?.cancel(); levelJob = lifecycleScope.launch { delay(700); level = null } },
        hold = { down ->
            if (down && player.isPlaying) { heldFrom = speed; player.setPlaybackSpeed(2f); show("2× while you hold") }
            else heldFrom?.let { player.setPlaybackSpeed(it); heldFrom = null; flash = null }
        },
    )

    /** One more jump of the profile's length. Quick ones add up, and the line says how far they went together. */
    private fun jump(way: Int) {
        touched++
        val now = android.os.SystemClock.elapsedRealtime()
        jumps = if (now < jumpUntil && jumpWay == way) jumps + 1 else 1
        jumpWay = way; jumpUntil = now + 1_200
        if (way < 0) player.seekBack() else player.seekForward()
        clock = clock.copy(first = player.currentPosition)
        show(if (way < 0) "Back ${jumps * Roaming.skipBack} s" else "Forward ${jumps * Roaming.skipForward} s")
    }

    /** A jump along the bar can be a slip of the thumb: for a few seconds one tap leads back. */
    private fun offerWayBack(from: Long, to: Long) {
        wayBack = WayBack.after(wayBack, from, to)
        wayBackJob?.cancel()
        if (wayBack != null) wayBackJob = lifecycleScope.launch { delay(WayBack.SECONDS * 1000L); wayBack = null }
    }

    private fun dropWayBack() { wayBackJob?.cancel(); wayBack = null }

    // ------------------------------------------------------------------ the page, the film, and which way up

    private val onTablet by lazy { resources.configuration.smallestScreenWidthDp >= 600 }
    private val device get() = if (onTablet) "tablet" else "phone"
    private val still get() = android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    /** Lays the film across the screen by a tap, or stands it up again. The stream goes on: only its frame moves. */
    private fun lay(on: Boolean) {
        touched++
        laid = on; laidNow = on; panel = null
        graph.keep[LAID] = if (on) "yes" else null
        if (!onTablet) requestedOrientation = if (on) SIDEWAYS else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        chrome = true
        if (on) watchTurns() else turning?.disable()
    }

    /**
     * Once the phone itself lies on its side the tap has done its work: from there on it turns with the
     * hand again. With the phone's own rotation switched off the tap stays the only way, and holds.
     */
    private fun watchTurns() {
        if (onTablet) return
        val l = turning ?: object : android.view.OrientationEventListener(this) {
            override fun onOrientationChanged(degrees: Int) {
                if (!laid || (degrees !in 60..120 && degrees !in 240..300)) return
                if (android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION, 0) != 1) return
                laid = false; laidNow = false; graph.keep[LAID] = null
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                disable()
            }
        }.also { turning = it }
        if (l.canDetectOrientation()) l.enable()
    }

    /** Back to the page: the film shrinks into the picture it came from. Where that cannot be, it fades. */
    private fun leave() {
        if (leaving || isFinishing) return
        val v = window.decorView
        val film = surface?.videoSurfaceView as? android.view.SurfaceView
        val smooth = !still && !small && problem == null && stage?.let { it.fits(v.width, v.height) && it.page != null || it.turned(v.width, v.height) != null } == true && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED
        if (!smooth) { finish(); cut(0, if (still) android.R.anim.fade_out else R.anim.film_away); return }
        player.pause()
        chrome = false; panel = null; nextUp = null
        WindowInsetsControllerCompat(window, v).show(WindowInsetsCompat.Type.systemBars())
        if (!shown || film == null) { leaving = true; return }
        val at = IntArray(2).also { film.getLocationInWindow(it) }
        val place = Rect(androidx.compose.ui.geometry.Offset(at[0].toFloat(), at[1].toFloat()), androidx.compose.ui.geometry.Size(film.width.toFloat(), film.height.toFloat()))
        FilmStage.frame(film) { b -> lastFrame = b?.let { it to place }; leaving = true }
    }

    /** How this screen gives way to the page under it. */
    @Suppress("DEPRECATION")
    private fun cut(enter: Int, exit: Int) {
        if (android.os.Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, enter, exit) else overridePendingTransition(enter, exit)
    }

    /** The first tap on a film tells one thing the picture answers to. The film goes on. A screen reader has its own ways. */
    private fun tell() {
        if (hinted) return
        hinted = true
        val h = PictureTouches.hint(graph.keep) ?: return
        hint = h
        lifecycleScope.launch { delay(5_000); if (hint === h) hint = null }
    }

    // ------------------------------------------------------------------ quality

    private fun quality(): QualityDesk? {
        val st = streaming ?: return null
        val s = session ?: return null
        val now = PictureQuality.now(st) ?: return null
        val files = st.watch.versions
        return QualityDesk(
            now, PictureQuality.cost(st.plan.deliveredKbps), PictureQuality.choices(st, s.quality, s.lowered), ::pickQuality,
            files.map { v -> QualityDesk.File(app.aurora.touch.versionLabel(v), v.fileId == st.playing.fileId) { playFile(v.fileId) } },
            // Only a size picked by hand can be kept for all. Auto is what plays without a pick.
            forAll = sizeForAll.takeIf { s.quality != "auto" && !request.leavesNoTrace }, setForAll = { on -> touched++; keepForAll(s.quality.takeIf { on }) },
            what = if (st.watch.isEpisode) "series" else "film",
        )
    }

    /** The same second in another size. The film goes on from where it is; a server that cannot leaves all as it was. */
    private fun pickQuality(label: String) {
        val s = session ?: return
        val at = player.currentPosition / 1000.0
        val req = request
        val name = streaming?.let { PictureQuality.choices(it, label, false) }?.firstOrNull { it.label == label }?.name ?: label
        val plays = player.playWhenReady
        touched++; loading = true
        lifecycleScope.launch {
            val r = try { if (label == "auto" && s.lowered) s.restore(at) else s.pick(at, label) } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (x: Throwable) { null }
            if (session !== s || request != req) return@launch
            if (r is app.aurora.silo.QualityChange.Changed) { sizePicked(label); show("Quality: $name", 2_000); load(req.copy(startAt = at), r.started, plays) }
            else { loading = false; show("Couldn’t change the quality. Try again.", 3_000) }
        }
    }

    /** Another file of the same film, from the same second. */
    private fun playFile(id: String) {
        touched++
        if (!request.leavesNoTrace) watching?.let { versions().put(it, id) }
        open(request.copy(fileId = id, startAt = player.currentPosition / 1000.0, audioTrackIndex = null, subtitleTrackIndex = null))
    }

    /** Light on the left half, sound on the right. Both change this film only, not the phone's own setting for light. */
    private fun setLevel(left: Boolean, by: Float) {
        levelJob?.cancel()
        if (left) {
            val a = window.attributes
            val now = level?.takeIf { it.first }?.second ?: a.screenBrightness.takeIf { it >= 0 }
                ?: runCatching { android.provider.Settings.System.getInt(contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
            val to = (now + by).coerceIn(0.01f, 1f)
            a.screenBrightness = to
            window.attributes = a
            level = true to to
        } else {
            val audio = getSystemService(AUDIO_SERVICE) as? android.media.AudioManager ?: return
            val most = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val now = level?.takeIf { !it.first }?.second ?: (audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / most.toFloat())
            val to = (now + by).coerceIn(0f, 1f)
            runCatching { audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(to * most), 0) }
            level = false to to
        }
    }

    // ------------------------------------------------------------------ small window

    private val hasSmall by lazy { packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    /** Android 12 and later slides into the small window by itself while the film plays; the shape follows the film. */
    private fun smallParams(): android.app.PictureInPictureParams {
        val v = player.videoSize
        val shape = if (v.width > 0 && v.height > 0) (v.width * v.pixelWidthHeightRatio / v.height).coerceIn(0.42f, 2.38f) else 16f / 9f
        return android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational((shape * 1000).toInt(), 1000))
            .apply { if (android.os.Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(Prefs.smallWindow && player.isPlaying && !locked && !extras.listening); setSeamlessResizeEnabled(true) } }.build()
    }

    private fun offerSmallWindow() { if (hasSmall && android.os.Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(smallParams()) } }

    private fun goSmall() {
        panel = null; chrome = false
        val went = hasSmall && runCatching { enterPictureInPictureMode(smallParams()) }.getOrDefault(false)
        if (!went) show("Small windows are off for this app in your $device’s settings", 2_500)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT < 31 && Prefs.smallWindow && hasSmall && player.isPlaying && problem == null && !extras.listening) goSmall()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        small = isInPictureInPictureMode
        if (isInPictureInPictureMode) { panel = null; chrome = false }
        // Closed with its cross, the activity is stopped already: the viewer is done with this film.
        else if (lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) finish()
    }

    // ------------------------------------------------------------------ sleep timer

    private fun chooseSleep(v: Int?) {
        touched++
        sleep = v; sleepLeft = null
        if (v != null && v != END) { sleepAt = android.os.SystemClock.elapsedRealtime() + v * 60_000L; sleepLeft = v * 60_000L }
        if (v == END) { nextUp = null; countLeft = null }
        show(when (v) { null -> "Sleep timer off"; END -> "Stops at the end"; else -> "Stops in $v minutes" })
    }

    private fun watchSleep() {
        val s = sleep ?: return
        if (s == END) return
        val left = sleepAt - android.os.SystemClock.elapsedRealtime()
        if (left <= 0) fallAsleep() else sleepLeft = left
    }

    /** Stops the film, keeps the place, and lets the screen go dark by itself. */
    private fun fallAsleep() {
        sleep = null; sleepLeft = null; slept = true; chrome = false; panel = null; nextUp = null; countLeft = null
        player.pause()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (local != null) note()
    }

    // ------------------------------------------------------------------ subtitles

    /** The subtitles this stream starts with: what the viewer picked before, else what the server chose for the profile. */
    private fun startSubtitles(st: StartedPlayback) {
        val plan = st.plan.subtitle
        side = if (local == null) SideText.usable(plan?.inventory.orEmpty()) else emptyList()
        val w = wish
        val fresh = side.filter { it.trackId !in sideBefore }
        val file = when {
            w == null -> side.firstOrNull { it.trackId == plan?.trackId && plan?.mode != "off" }
            w.off -> null
            else -> (if (w.newest) fresh.lastOrNull { SubtitleRules.same(it.language, w.language) } else null)
                ?: side.firstOrNull { SubtitleRules.same(it.language, w.language) && it.label == w.label }
                ?: side.firstOrNull { SubtitleRules.same(it.language, w.language) && w.language != null && w.newest }
        }
        chosenInside = if (w == null && file == null && plan != null && plan.mode != "off") plan.inventory.filter { it.delivery == "embedded" }.indexOfFirst { it.trackId == plan.trackId }.takeIf { it >= 0 } else null
        if (file != null) showSide(file)
        else if (w?.off == true) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        else if (w != null) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(w.language).build()
        listSubtitles()
    }

    private fun showSide(t: SubtitleTrack) {
        val url = graph.silo.streamUrl(t.url ?: return)
        sideJob?.cancel()
        sideNow = t; sideCues = emptyList()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        listSubtitles()
        sideJob = lifecycleScope.launch {
            val late = launch { delay(4_000); show(SideText.SLOW, 3_500) }
            val lines = sideText.load(t, url)
            late.cancel()
            lines.fault?.let { sideNow = null; listSubtitles(); show(it, 3_500); return@launch }
            while (isActive) {
                val now = SideText.at(lines.cues, player.currentPosition + offsetMs - delayMs)
                if (now != sideCues) sideCues = now
                delay(80)
            }
        }
    }

    private fun hideSide() { sideJob?.cancel(); sideJob = null; sideNow = null; sideCues = emptyList() }

    private fun sideName(t: SubtitleTrack): String {
        val lang = t.language?.takeIf { it.isNotBlank() && it != "und" }?.let { app.aurora.silo.languageName(it) }?.ifBlank { null }?.replaceFirstChar { it.titlecase() }
        val label = t.label?.takeIf { it.isNotBlank() && !it.equals(lang, ignoreCase = true) }
        return listOfNotNull(lang, label, "Forced".takeIf { t.forced }, "SDH".takeIf { t.hearingImpaired && label?.contains("SDH", true) != true }).joinToString(" · ").ifBlank { "Subtitles" }
    }

    /** Off, the film's own, then the files beside it. */
    private fun listSubtitles() {
        val now = sideNow
        val seen = streamTracks.map { it.label }.toMutableSet()
        val files = side.map { t ->
            var name = sideName(t)
            var n = 1
            while (!seen.add(if (n == 1) name else "$name ($n)")) n++
            if (n > 1) name = "$name ($n)"
            TrackChoice(name, now?.trackId == t.trackId, language = t.language, part = t.forced) { touched++; show("Subtitles: $name"); wished(TextWish(language = t.language, label = t.label)); showSide(t) }
        }
        val inside = if (now == null) streamTracks else streamTracks.map { it.copy(chosen = false) }
        subtitles = listOf(TrackChoice("Off", now == null && inside.none { it.chosen }) { subtitlesOff() }) + inside + files
    }

    /** Asks the server to fetch a found file, then opens the stream again at the same second with it on. */
    private suspend fun fetchSubtitle(r: SubtitleResult) {
        val file = fileId ?: return
        sideBefore = side.map { it.trackId }.toSet()
        graph.catalog.downloadSubtitle(file, r)
        wished(TextWish(language = r.language, newest = true))
        // A new file has its own timing.
        streaming?.let { delays.remove(delayKey(it)); texts().time(delayKey(it), 0) }
        show("Subtitles added", 2_000)
        retry()
    }

    // ------------------------------------------------------------------ around the film

    /** What the sheets need and the film does not wait for: small pictures, faces, and whether missing subtitles can be looked for. */
    private fun around(st: StartedPlayback) {
        val w = st.watch
        val here = local != null
        fileId = st.playing.fileId.takeIf { !here }
        faces = w.cast.distinctBy { it.name }.take(30)
        lifecycleScope.launch {
            if (faces.isEmpty() && !here) w.seriesId?.let { id -> runCatching { graph.catalog.item(id) }.getOrNull()?.let { if (request.contentId == w.id || watching?.id == w.id) faces = it.cast.distinctBy { c -> c.name }.take(30) } }
        }
        // Whether there is a next episode is asked early, so the button for it stands only where it leads somewhere.
        if (w.isEpisode) lifecycleScope.launch { delay(3_000); if (loaded?.contentId == w.id && !nextAsked && next == null) lookForNext() }
        if (here) { canFind = false; return }
        lifecycleScope.launch {
            val f = st.playing.fileId
            if (st.playing.trickplayAvailable) runCatching { graph.catalog.trickplay(w.id, f) }.getOrNull()?.let { t -> if (fileId == f) trick = t.copy(sheets = t.sheets.map { s -> s.copy(url = graph.catalog.imageUrl(s.url) ?: s.url) }) }
            trick?.takeIf { fileId == f && app.aurora.touch.DataPrefs.barcode(graph) }?.let { PhoneBarcode.make(applicationContext, graph.titleData, w.id, it) { fileId == f } }
        }
        lifecycleScope.launch { canFind = runCatching { graph.catalog.subtitleProvidersOn() }.getOrDefault(false) }
    }

    /** Another title from inside the player. The place in this one is saved first, as when it closes. */
    private fun playOther(i: Item) {
        touched++
        goOn(PlayRequest(i.playTarget, startAt = if (i.isEpisode && i.seriesId == watching?.seriesId && i.played) 0.0 else null, incognito = request.incognito))
    }

    private fun desk() = PlayerDesk(
        item = watching,
        louder = if (voicesOffered) Prefs.louderVoices else null,
        setLouder = { on ->
            touched++
            val ok = voices.set(player.audioSessionId, on)
            if (ok) Prefs.chooseLouderVoices(on) else { voicesOffered = false; Prefs.chooseLouderVoices(false); show("This $device has no such sound effect", 2_500) }
        },
        delayMs = delayMs, setDelay = { v -> touched++; timing(v); timingKey?.let { k -> delays[k] = v; if (!request.leavesNoTrace) texts().time(k, v) } },
        sleep = sleep, setSleep = ::chooseSleep,
        seasons = { watching?.seriesId?.let { graph.catalog.seasons(it) }.orEmpty() },
        episodes = { n -> watching?.seriesId?.let { graph.catalog.episodes(it, n) }.orEmpty() },
        others = { graph.catalog.home().let { app.aurora.silo.lounge.OnDeck.pick(it, watching?.seriesId ?: watching?.id) } },
        play = ::playOther,
        canFind = canFind && fileId != null,
        find = { l -> graph.catalog.searchSubtitles(fileId.orEmpty(), listOf(l)) },
        fetch = ::fetchSubtitle,
        titlesOf = { id -> graph.catalog.query(app.aurora.silo.CatalogQuery(personId = id, sort = "release_date", limit = 60)).items },
        image = { graph.catalog.imageUrl(it) },
        quality = quality(),
        about = { graph.catalog.item(it.id) },
        listed = { app.aurora.touch.Listed.of(it.id, it.userState?.inWatchlist) },
        list = { i, on -> graph.catalog.setWatchlist(i.id, on); app.aurora.touch.Listed.now[i.id] = on },
        places = extras.desk(),
    )

    /** Listen mode's dark page, in place of the picture's controls. False: the picture has the screen. What needs an answer ends it: a problem, the end, a question. */
    @Composable
    private fun listenPage(state: ChromeState, desk: PlayerDesk): Boolean {
        if (!extras.listening) return false
        if (problem != null || finale != null || wondering != null || slept) { androidx.compose.runtime.SideEffect { extras.leaveListen() }; return false }
        ListenLayer(state, { player.currentPosition }, { extras.jump(it) }, { actions.playPause() }, { panel = ChromePanel.Sleep }) { extras.leaveListen() }
        PlayerPanels(panel.takeIf { it == ChromePanel.Sleep }, state, actions, { panel = it; touched++ }, emptyList(), emptyList(), desk)
        return true
    }

    /** A short line in the middle of the picture for a moment. */
    private fun show(text: String, ms: Long = 1_200) {
        flash = text
        flashJob?.cancel()
        flashJob = lifecycleScope.launch { delay(ms); flash = null }
    }

    /** Another title in this one's place, by a tap or by itself: for a few seconds a pill leads back to the second this one was left at. */
    private fun goOn(req: PlayRequest) {
        val at = player.currentPosition.takeIf { loaded == request && it > 0 }?.let { if (over) (it - NextEpisode.BEFORE_END_MS).coerceAtLeast(0) else it }
        val back = at?.takeIf { req.contentId != request.contentId }?.let { NextEpisode.back(watching, clockText(it)) to request.copy(startAt = it / 1000.0) }
        open(req)
        cameFrom = back
    }

    /** The Next episode button: the one after this, fetched now if the credits have not fetched it yet. */
    /** Next, tapped. A slip of the thumb costs nothing: for a few seconds one tap leads back to the second it was left at. */
    private fun playNext() {
        lifecycleScope.launch {
            if (next == null) lookForNext()
            val n = next
            if (n != null) goOn(nextRequest(n)) else show(if (nextLost) NO_NEXT else "This is the last episode", 2_500)
        }
    }

    /** The sound and subtitle lists for the sheet, with Off first among the subtitles. */
    private fun readTracks(t: Tracks) {
        fun choices(type: Int): List<TrackChoice> {
            val out = mutableListOf<TrackChoice>()
            val all = t.groups.filter { it.type == type }.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it, true) }.map { g.getTrackFormat(it) } }
            val names = TrackWords.apart(all.map { f -> trackName(f, type) }, all.map { f -> trackMore(f, type) }).iterator()
            t.groups.filter { it.type == type }.forEach { g ->
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i, true)) continue
                    val described = type == C.TRACK_TYPE_AUDIO && Described.says(g.getTrackFormat(i))
                    val name = names.next()
                    val said = name
                    val f = g.getTrackFormat(i)
                    out += TrackChoice(name, g.isTrackSelected(i), described, f.language, f.selectionFlags and C.SELECTION_FLAG_FORCED != 0) { show((if (type == C.TRACK_TYPE_AUDIO) "Sound: " else "Subtitles: ") + said); pickTrack(g, i) }
                }
            }
            return out
        }
        sound = choices(C.TRACK_TYPE_AUDIO)
        if (soundWaits) wishedSound(t)
        // The server chose one of the film's own for this profile: switch it on now that the tracks are known.
        chosenInside?.let { n ->
            val own = t.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.length > 0 }
            if (own.isNotEmpty()) { chosenInside = null; own.getOrNull(n)?.takeIf { !it.isSelected && it.isTrackSupported(0, true) }?.let { selectTrack(it, 0) } }
        }
        streamTracks = choices(C.TRACK_TYPE_TEXT)
        listSubtitles()
    }

    private fun pickTrack(g: Tracks.Group, i: Int) {
        touched++
        if (g.type == C.TRACK_TYPE_AUDIO) watching?.let { w -> val f = heard(g, i); soundWish = SoundWish(w.belongs(), f.language, f.label, f.described, f.channels).also { if (!request.leavesNoTrace) sounds().put(it) } }
        if (g.type == C.TRACK_TYPE_TEXT) { hideSide(); wished(g.getTrackFormat(i).let { TextWish(language = it.language, label = it.label) }) }
        selectTrack(g, i)
    }

    /** Subtitles picked by hand: they hold from here on, for a series in every episode. That is said once. */
    private fun wished(w: TextWish) {
        wish = w
        val i = watching ?: return
        wishOf = i.belongs()
        if (request.leavesNoTrace) return
        texts().put(i, app.aurora.touch.TextPick(w.off, w.language, w.label))
        if (texts().says(i)) show((flash ?: "Subtitles") + ". Kept for this series.", 3_000)
    }

    private fun texts() = app.aurora.touch.TextMemory(graph.keep, graph.store.profile?.id)

    private fun sounds() = app.aurora.touch.SoundMemory(graph.keep, graph.store.profile?.id)

    /** The sound picked by hand for [i]: a moment ago, or in an episode of the series some other day. */
    private fun wishFor(i: Item): SoundWish? = soundWish?.takeIf { it.holds(i) } ?: sounds().of(i)

    private fun heard(g: Tracks.Group, i: Int) = heard(g.getTrackFormat(i))
    private fun heard(f: Format) = SoundWish.Track(f.language, f.label, Described.says(f), f.channelCount.takeIf { it > 0 })

    /** Puts the sound picked in another episode, or before a fresh stream, on this one's tracks. Once: a new pick wins. */
    private fun wishedSound(t: Tracks) {
        val all = t.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it, true) }.map { g to it } }
        if (all.isEmpty()) return
        soundWaits = false
        val at = soundWish?.match(all.map { (g, i) -> heard(g, i) }) ?: return
        val (g, i) = all[at]
        if (!g.isTrackSelected(i)) selectTrack(g, i)
    }

    private fun selectTrack(g: Tracks.Group, i: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(g.type, false)
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
            .build()
    }

    private fun subtitlesOff() {
        touched++; show("Subtitles off")
        hideSide(); wished(TextWish(off = true)); chosenInside = null
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        listSubtitles()
    }

    @Composable
    private fun Screen() = BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val talkBack = remember { (getSystemService(ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true }
        // Held upright, the film stands at the top and its controls stay under it. Laid across, they come and go.
        val upright = if (small || laid) null else uprightPicture(maxWidth, maxHeight, WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
        val bigScreen = maxWidth >= 1000.dp && maxHeight >= 600.dp
        val clearOfBar = if (bigScreen) CLEAR_OF_BAR_BIG else CLEAR_OF_BAR
        val wide = constraints.maxWidth; val high = constraints.maxHeight
        val filmAt = with(LocalDensity.current) { upright?.let { (top, tall) -> Rect(0f, top.toPx(), wide.toFloat(), (top + tall).toPx()) } ?: Rect(0f, 0f, wide.toFloat(), high.toFloat()) }

        // ---- from the page to the film, and back
        val calm = LocalStill.current
        val grows = !calm && stage?.fits(wide, high) == true
        val open = remember { Animatable(if (stage == null) 1f else 0f) }
        LaunchedEffect(Unit) { open.animateTo(1f, if (calm || !grows) tween(Motion.QUICK) else Motion.page(false)) }
        LaunchedEffect(leaving) {
            if (!leaving) return@LaunchedEffect
            // A film that is still opening turns round where it is, with the speed it has.
            open.animateTo(0f, Motion.page(false))
            // Over the still of the page nothing is seen of the change. After a turn there is none: the black gives way to the page itself.
            finish(); cut(0, if (grows) 0 else R.anim.film_away)
        }
        val arrived by remember { androidx.compose.runtime.derivedStateOf { open.value > 0.995f && !open.isRunning } }
        val covered = leaving || (problem == null && (!shown || !arrived))
        val veil = animateFloatAsState(if (covered) 1f else 0f, if (covered) snap() else tween(400), label = "veil")
        val curtain by remember { androidx.compose.runtime.derivedStateOf { veil.value > 0f } }
        // Upright the clock and the battery stay in sight, as on every page. Across the screen the film has it all.
        LaunchedEffect(upright == null, arrived, small) {
            if (leaving || small || !arrived) return@LaunchedEffect
            WindowInsetsControllerCompat(window, window.decorView).apply { if (upright == null) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars()) }
        }
        // The way back to the episode Next was tapped in stands for five seconds of the new one.
        LaunchedEffect(cameFrom, shown) { if (cameFrom != null && shown) { delay(NextEpisode.SECONDS * 1000L); cameFrom = null } }

        // The controls hide while the film plays and nobody touches them. A screen reader keeps them.
        LaunchedEffect(chrome, playing, panel, touched, upright == null) {
            if (chrome && playing && panel == null && !talkBack) { delay(HIDE_MS); chrome = false }
        }
        LaunchedEffect(chrome, panel, upright == null) {
            while (chrome || panel != null || upright != null) {
                clock = Triple(player.currentPosition, player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L, player.bufferedPosition)
                delay(250)
            }
        }
        val (pos, dur, buf) = clock
        val ends = if (dur > 0) {
            val now = java.time.LocalTime.now()
            ShowTimes.endsAt(kotlinx.datetime.LocalTime(now.hour, now.minute, now.second), (dur - pos) / 1000.0, speed)
        } else null
        val ep = watching?.takeIf { it.isEpisode }
        val desk = desk()
        val state = ChromeState(
            title = ep?.seriesTitle ?: title,
            detail = listOfNotNull(ep?.episodeLabel, ep?.title?.takeIf { it.isNotBlank() && ep.seriesTitle != null }, ends).joinToString("  ·  ").ifBlank { null },
            playing = playing, loading = loading || buffering,
            positionMs = pos, durationMs = dur, bufferedMs = buf, fill = fill, speed = speed,
            backSeconds = Roaming.skipBack, forwardSeconds = Roaming.skipForward, episode = ep?.seriesId != null, hasNext = hasNext, chapters = chapters,
            sleep = when (sleep) { null -> null; END -> "At the end"; else -> sleepLeft?.let { SleepTimer.label(it) } },
            barcode = app.aurora.touch.rememberBarcode(watching, graph),
            faces = faces, trick = trick, trickOffsetMs = offsetMs, picture = { graph.catalog.imageUrl(it) }, smallWindow = hasSmall,
            others = local == null && request.channelId == null && request.shuffleId == null,
            logo = watching?.logoUrl?.takeIf { Roaming.titleArt }?.let { graph.catalog.imageUrl(it) },
            quality = desk.quality?.now, laid = laid && maxHeight > maxWidth || laid && !onTablet, places = extras.tools(dur),
            score = app.aurora.touch.pauseScore(graph, ep.takeIf { local == null }, !playing && !loading && !buffering),
        )
        // A wait that lasts gets words, so nobody wonders whether the app hangs.
        var waited by remember { mutableStateOf(0) }
        LaunchedEffect(loading || buffering, problem) {
            waited = 0
            if ((loading || buffering) && problem == null) { delay(5_000); waited = 1; if (loading) { delay(20_000); waited = 2 } }
        }
        val waiting = if (waited > 0 && local == null && problem == null && (loading || buffering))
            (when { waited == 2 -> "Still preparing. A large file takes a while."; loading -> "Your server is preparing this"; else -> "Waiting for your server" }) else null

        // One frame for the film, its subtitles and its touches: turning the device moves the frame, and the film goes on in it.
        val frame = if (upright != null) Modifier.padding(top = upright.first).fillMaxWidth().height(upright.second) else Modifier.fillMaxSize()
        val fills = fill && upright == null
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = this@PlayerActivity.player
                    useController = false
                    keepScreenOn = true
                    resizeMode = resize(fills)
                    // Media3 draws subtitles inside the picture's frame, and Fill makes that frame taller
                    // than the screen: the last line would be cut off. They get a layer of their own.
                    subtitleView?.visibility = android.view.View.GONE
                    surface = this
                }
            },
            update = { it.resizeMode = resize(fills) },
            modifier = frame,
        )
        AndroidView(
            factory = { ctx -> SubtitleView(ctx) },
            update = {
                SubtitleLook.dress(it, small, upright != null)
                val low = SubtitleLook.bottom(Prefs.subHeight)
                val barred = chrome && panel == null && upright == null
                val free = if (barred) maxOf(0.3f, low) else low
                it.setBottomPaddingFraction(free)
                // With the timing or look sheet open and no line on screen, a sample shows what the change does.
                val lines = if (sideNow != null) sideCues else cues.cues
                it.setCues(if (lines.isEmpty() && panel == ChromePanel.Look) SubtitleLook.sample else SubtitleLook.placed(lines, free, barred))
            },
            modifier = frame,
        )
        Box(
            frame
                .pictureGestures(
                    { fill && upright == null },
                    // The same tap does the same either way up: the buttons come and go. Upright that is one, on the picture.
                    toggle = { if (!talkBack) tell(); chrome = !chrome; touched++ }, if (upright != null) uprightActions else actions,
                )
                .semantics {
                    contentDescription = "Video"
                    if (upright == null) onClick(label = if (chrome) "Hide the controls" else "Show the controls") { chrome = !chrome; true }
                },
        )
        // The timer takes the light down before it stops the film.
        sleepLeft?.let { left -> SleepTimer.dim(left).takeIf { it > 0f }?.let { d -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = d * 0.85f))) } }
        if (curtain) FilmCurtain(
            stage, grows, art, lastFrame?.first, lastFrame?.second ?: filmAt, { open.value }, { veil.value }, toward = if (leaving) stage?.turned(wide, high) else null,
        )
        // In the small window Android draws the only controls.
        if (small || leaving || !arrived && grows) return@BoxWithConstraints
        if (listenPage(state, desk)) return@BoxWithConstraints

        val skipPill: (@Composable (Modifier) -> Unit)? = skip?.takeIf { nextUp == null || nextDismissed }?.let { m ->
            { mod -> PillButton(PlayMarks.label(m.kind), primary = true, onClick = { offerWayBack(player.currentPosition, (m.end * 1000).toLong()); player.seekTo((m.end * 1000).toLong()); skip = null }, modifier = mod) }
        }
        val undoPill: (@Composable (Modifier) -> Unit)? = undo?.let { m ->
            { mod ->
                Row(
                    mod.filmGlass(RoundedCornerShape(G.rCard)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    T(PlayMarks.skippedLabel(m.kind), Type.label, color = G.ink)
                    PillButton(PlayMarks.undoLabel(m.kind), onClick = { player.seekTo((m.start * 1000).toLong()); undo = null })
                }
            }
        }
        val backPill: (@Composable (Modifier) -> Unit)? = wayBack?.let { ms ->
            { mod -> PillButton("Back to ${clockText(ms)}", app.aurora.touch.design.Icons.restart, onClick = { touched++; player.seekTo(ms); clock = clock.copy(first = ms); dropWayBack() }, modifier = mod.filmGlass(G.pill)) }
        }
        val lastPill: (@Composable (Modifier) -> Unit)? = cameFrom?.let { (words, req) ->
            { mod -> PillButton(words, app.aurora.touch.design.Icons.restart, onClick = { touched++; open(req) }, modifier = mod.filmGlass(G.pill)) }
        }
        val stay: (@Composable (Modifier) -> Unit)? = sleepLeft?.takeIf { it < SleepTimer.FADE_SECONDS * 1000L }?.let { { mod -> PillButton("Keep watching", primary = true, onClick = { chooseSleep(null) }, modifier = mod) } }
        val say: @Composable (Modifier) -> Unit = { mod ->
            Column(mod, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                T(waiting.orEmpty(), Type.label, color = G.ink, align = TextAlign.Center, shadow = true)
                if (waited == 2) PillButton("Try again", onClick = { retry() })
            }
        }

        val nextLine: (@Composable (Modifier) -> Unit)? = nextUp?.takeIf { !nextDismissed }?.let { n ->
            { mod -> Box(mod) { NextLine(heading(n, n.title), countLeft, over, onPlay = { goOn(nextRequest(n)) }, onStay = { if (over) leave() else { nextDismissed = true; countLeft = null } }) } }
        }
        if (upright != null) {
            if (problem == null && !locked) UprightPlayer(state, actions, { p -> panel = p; touched++ }, upright.first, upright.second, Aura.color.takeIf { Aura.on && Aura.lit }, (nextLine ?: stay ?: lastPill ?: undoPill ?: skipPill ?: backPill ?: say.takeIf { waiting != null })?.let { one -> { one(Modifier) } })
        } else {
            if (problem == null) PlayerControls(state, chrome && !locked && (panel == null || bigScreen), actions) { p -> panel = p; touched++ }
            if ((loading || buffering) && !chrome && problem == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            if (waiting != null) say(Modifier.align(Alignment.Center).padding(top = if (bigScreen) 208.dp else 176.dp))
            stay?.invoke(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = clearOfBar))
            if (!locked) skipPill?.invoke(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = clearOfBar))
            if (!locked) (lastPill ?: undoPill ?: backPill)?.invoke(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 24.dp, bottom = clearOfBar))
        }
        Box(frame) {
            Flash(flash, Modifier.align(Alignment.Center).padding(bottom = if (upright != null) 0.dp else if (bigScreen) 196.dp else 140.dp))
            LevelSide(level, Modifier.then(if (upright == null) Modifier.safeDrawingPadding() else Modifier).padding(if (upright == null) 24.dp else 12.dp))
        }
        if (upright != null && chrome && !locked && !slept && wondering == null && problem == null && !loading && !buffering && panel == null && hint == null) Box(frame) { PictureButton(playing, Modifier.align(Alignment.Center)) { actions.playPause(); touched++ } }
        if (upright == null) nextUp?.takeIf { !nextDismissed && !locked }?.let { n ->
            NextUpCard(
                heading(n, n.title), countLeft, over, onPlay = { goOn(nextRequest(n)) },
                onStay = { if (over) leave() else { nextDismissed = true; countLeft = null } },
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = clearOfBar).widthIn(max = 440.dp),
            )
        }
        PlayerPanels(panel, state, actions, { panel = it; touched++ }, sound, subtitles, desk, upright?.let { it.first + it.second }, mood = Aura.color.takeIf { Aura.on && Aura.lit })
        Box(frame) { hint?.let { TouchHint(it, Modifier.align(if (upright != null) Alignment.Center else Alignment.TopCenter).then(if (upright != null) Modifier.padding(16.dp) else Modifier.safeDrawingPadding().padding(top = 80.dp))) } }
        if (locked) LockLayer { locked = false; chrome = true; touched++ }
        if (slept) Asleep()
        wondering?.let { req -> StillThere(next?.let { heading(it, it.title) }, { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); wondering = null; hand(); goOn(req) }) { leave() } }
        finale?.takeIf { problem == null }?.let { end -> EndPage(end, { graph.catalog.imageUrl(it) }, EndPicks(
            play = { i -> goOn(PlayRequest(i.playTarget, incognito = request.incognito)) },
            // Simple mode has no title pages: there the name plays, as the picture does.
            open = { i -> if (Prefs.simple) goOn(PlayRequest(i.playTarget, incognito = request.incognito)) else { app.aurora.touch.TitleAsked.open(i); leave() } },
            listed = desk.listed,
            list = { i, on -> app.aurora.touch.Doing.list(graph, i.id, on) },
        ), ::rate) { leave() }; app.aurora.touch.Notice.Host(this, 0) }
        problem?.let { p ->
            Column(
                Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 480.dp)
                    .clip(RoundedCornerShape(G.rPanel)).background(G.surface.copy(alpha = 0.97f)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                T(p, Type.body, color = G.ink, align = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p == NO_NEXT) PillButton("Try again", primary = true, onClick = { problem = null; loading = true; ended() })
                    else {
                        PillButton("Try again", primary = true, onClick = { retry() })
                        if (p == STALLED && session?.canLower == true) PillButton("Lower quality", onClick = { lighter() })
                        else if (otherFile() != null) PillButton("Try another version", onClick = { playOtherFile() })
                    }
                    PillButton("Close", onClick = { leave() })
                }
            }
        }
    }

    /** Upright, two fingers pulled apart lay the film across the screen: there is nothing to fill in a small frame. */
    private val uprightActions = ChromeActions(
        playPause = { actions.playPause() }, back = { actions.back() }, forward = { actions.forward() }, setFill = { if (it) lay(true) },
        level = { l, by -> actions.level(l, by) }, levelDone = { actions.levelDone() }, hold = { actions.hold(it) }, poke = { actions.poke() },
    )


    /** What the viewer finds after dozing off. */
    @Composable
    private fun Asleep() = Box(Modifier.fillMaxSize().background(Color(0xE6000000)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).widthIn(max = 480.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T("Sleep timer: playback stopped", Type.lead, color = G.ink, align = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            T("Your place is saved.", Type.body, color = G.inkDim, align = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Keep watching", primary = true, onClick = {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    slept = false
                    if (over) playNext() else player.play()
                })
                PillButton("Close", onClick = { leave() })
            }
        }
    }

    private fun resize(fill: Boolean) = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT

    /** What else is known of a track, told when two would read the same: "Dolby Digital Plus", "commentary", its place in the file's own numbering. */
    private fun trackMore(f: Format, type: Int): List<String> = listOfNotNull(
        when {
            f.roleFlags and C.ROLE_FLAG_COMMENTARY != 0 -> "commentary"
            Described.says(f) -> "describes the picture"
            type == C.TRACK_TYPE_AUDIO && f.roleFlags and C.ROLE_FLAG_DUB != 0 -> "dubbed"
            else -> null
        },
        if (type == C.TRACK_TYPE_AUDIO) TrackWords.codec(f.sampleMimeType) else null,
        f.averageBitrate.takeIf { type == C.TRACK_TYPE_AUDIO && it > 0 }?.let { "${it / 1000} kbps" },
        f.metadata?.let { m -> (0 until m.length()).map { m[it] }.filterIsInstance<androidx.media3.extractor.metadata.id3.TextInformationFrame>().firstOrNull { it.id == "TIT2" }?.values?.firstOrNull() }?.takeIf { it.isNotBlank() },
    )

    /** A sound or subtitle line: "French · Stereo", "English · SDH". */
    private fun trackName(f: Format, type: Int): String {
        val lang = f.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
            ?.let { java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.getDefault()) }
            ?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.titlecase() }
        val label = f.label?.takeIf { it.isNotBlank() && !it.equals(lang, ignoreCase = true) }
        val bits = mutableListOf<String>()
        if (type == C.TRACK_TYPE_AUDIO) when (f.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }?.let(bits::add)
        if (type == C.TRACK_TYPE_TEXT) {
            if (f.selectionFlags and C.SELECTION_FLAG_FORCED != 0) bits += "Forced"
            if (f.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND != 0) bits += "SDH"
        }
        val head = listOfNotNull(lang, label).joinToString(" · ").ifBlank { if (type == C.TRACK_TYPE_AUDIO) "Sound track" else "Subtitles" }
        return (listOf(head) + bits).joinToString(" · ")
    }
}

/** Across the screen, whichever way the hand holds it. */
private const val SIDEWAYS = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

/** Tells tracks apart that would read the same. */
internal object TrackWords {
    /** [more] is what else is known of each, the most telling first. A fact is added where it differs within the group; a number only when nothing does. */
    fun apart(names: List<String>, more: List<List<String>>): List<String> {
        val out = names.toMutableList()
        names.indices.groupBy { names[it] }.values.filter { it.size > 1 }.forEach { same ->
            // Fact by fact, until every one of them reads differently.
            val most = same.maxOf { more[it].size }
            for (k in 0 until most) {
                if (same.map { out[it] }.toSet().size == same.size) break
                val facts = same.associateWith { i -> more[i].firstOrNull { f -> same.any { o -> o != i && f !in more[o] } && f !in out[i] } }
                facts.forEach { (i, f) -> if (f != null) out[i] = out[i] + " · " + f }
            }
        }
        val seen = HashMap<String, Int>()
        return out.map { n -> val c = (seen[n] ?: 0) + 1; seen[n] = c; if (c > 1) "$n · ${place(c)}" else n }
    }

    /** "second track": where nothing else tells two apart, words do and not a bare number. */
    private fun place(n: Int): String = listOf("second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth").getOrNull(n - 2)?.let { "$it track" } ?: "track $n"

    fun codec(mime: String?): String? = when (mime) {
        "audio/eac3-joc" -> "Dolby Atmos"; "audio/eac3" -> "Dolby Digital Plus"; "audio/ac3" -> "Dolby Digital"; "audio/true-hd" -> "TrueHD"
        "audio/vnd.dts" -> "DTS"; "audio/vnd.dts.hd", "audio/vnd.dts.hd;profile=lbr" -> "DTS-HD"
        "audio/mp4a-latm" -> "AAC"; "audio/flac" -> "FLAC"; "audio/opus" -> "Opus"; "audio/mpeg" -> "MP3"; "audio/raw" -> "PCM"
        else -> null
    }
}

/** The size picked in the player, kept on this device for a profile together with the setting it stood over. */
internal object QualityKept {
    private fun key(p: app.aurora.silo.Profile) = "player.quality.${p.id}"
    fun read(keep: app.aurora.touch.Keep, p: app.aurora.silo.Profile?): String? {
        val (label, over) = p?.let { keep[key(it)] }?.split('|', limit = 2)?.takeIf { it.size == 2 } ?: return null
        return label.takeIf { it.isNotEmpty() && over == p.qualityPreference }
    }
    fun write(keep: app.aurora.touch.Keep, p: app.aurora.silo.Profile?, label: String?) {
        if (p != null) keep[key(p)] = if (label == null || label == "auto") "" else "$label|${p.qualityPreference}"
    }
}
