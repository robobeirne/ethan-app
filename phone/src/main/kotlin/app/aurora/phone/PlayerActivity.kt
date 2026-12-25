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
    /** The place among the film's own subtitles that the server chose, until the tracks are read. */
    private var chosenInside: Int? = null
    private var streamTracks: List<TrackChoice> = emptyList()
    private var delayMs by mutableStateOf(0)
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
    /** The request whose stream the player holds. */
    private var loaded: PlayRequest? = null
    /** Set while the app is out of sight: the stream went back to Silo, this reopens it at the same second. */
    private var parked: PlayRequest? = null
    /** The viewer left the app. Not the same as "not started yet": a file on this phone is ready before [onStart]. */
    private var away = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        title = intent.getStringExtra(TITLE).orEmpty()
        art = intent.getStringExtra(ART)
        fill = Prefs.pictureFit == "fill"
        // One film at a time: a small window still open gives way to the title just chosen.
        inFront?.get()?.takeIf { it !== this }?.finish()
        inFront = java.lang.ref.WeakReference(this)

        renderers = ShiftedText(this)
            // The FFmpeg decoder comes after the phone's own, for TrueHD, DTS and other sound the phone cannot decode.
            .apply { setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON); setEnableDecoderFallback(true) }
        player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, OkHttpDataSource.Factory(graph.http))))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true) // headphones out: pause, as every phone player does
            // The profile's own intervals, as Silo keeps them for every device.
            .setSeekBackIncrementMs(Roaming.skipBack * 1000L).setSeekForwardIncrementMs(Roaming.skipForward * 1000L)
            .build()
        mediaSession = runCatching { MediaSession.Builder(this, player).setId(BuildConfig.BRAND_KEY + "-phone").build() }.getOrNull()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) loading = false
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) ended()
            }
            override fun onRenderedFirstFrame() { shown = true }
            override fun onCues(cueGroup: CueGroup) { cues = cueGroup }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; if (isPlaying) slept = false; offerSmallWindow() }
            override fun onAudioSessionIdChanged(audioSessionId: Int) { if (Prefs.louderVoices) voicesOffered = voices.set(audioSessionId, true) }
            override fun onVideoSizeChanged(videoSize: VideoSize) { offerSmallWindow() }
            override fun onTracksChanged(tracks: Tracks) { readTracks(tracks) }
            override fun onPlayerError(error: PlaybackException) {
                if (!anotherWay(error)) { problem = PlayerWords.stopped(error.errorCode); loading = false }
            }
        })

        if (Prefs.louderVoices) voicesOffered = voices.set(player.audioSessionId, true)

        setContent {
            TouchTheme(stage = true) {
                BackHandler {
                    when {
                        locked -> show("Locked. Tap Unlock first")
                        panel == ChromePanel.Look || panel == ChromePanel.Timing || panel == ChromePanel.Find -> panel = ChromePanel.Tracks
                        panel != null -> panel = null
                        else -> finish()
                    }
                }
                Screen()
            }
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
        art = intent.getStringExtra(ART)
        failedFiles.clear()
        open(request(intent))
    }

    /** Starts a Silo session for [req] and hands its stream to the player. */
    private fun open(req: PlayRequest, play: Boolean = true) {
        if (req.contentId != request.contentId) { shown = false; if (watching != null) art = null; failedFiles.clear() }
        problem = null; loading = true; nextLost = false; triedOther = false; nextUp = null; next = null; nextAsked = false; nextDismissed = false; countLeft = null; over = false
        skip = null; undo = null; marks = null; request = req; bufferingSince = 0L; slept = false
        hideSide(); side = emptyList(); chosenInside = null; trick = null; fileId = null
        lifecycleScope.launch {
            closeSession()
            val profile = graph.store.profile
            if (profile == null) { problem = "Choose a profile first."; loading = false; return@launch }
            if (openLocal(req, play)) return@launch
            val s = PlaybackSession(graph.silo, graph.silo, PhoneCapabilities.measure(this@PlayerActivity, BuildConfig.VERSION_NAME), profile)
            session = s
            try {
                val st = s.start(req)
                title = heading(st.watch, title)
                watching = st.watch
                if (art == null) art = graph.catalog.imageUrl(st.watch.seriesBackdropUrl ?: st.watch.backdropUrl)
                load(req, st, play)
            } catch (e: PlaybackUnavailable) {
                problem = e.message; loading = false
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                problem = failureText(e); loading = false
            }
        }
    }

    /** Plays the copy on this phone when there is one: it needs no server and takes none of the account's streams. */
    private suspend fun openLocal(req: PlayRequest, play: Boolean): Boolean {
        // A channel and a shuffle live on the server. A version picked by hand plays from here only when it is this one.
        if (req.channelId != null || req.shuffleId != null || graph.demo) return false
        val found = withContext(Dispatchers.IO) { graph.offline.open(req.contentId) } ?: return false
        if (req.fileId != null && req.fileId != found.download.fileId) return false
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
        player.setMediaItem(item, (PlayMarks.startSeconds(req, st) * 1000).toLong().coerceAtLeast(0))
        loaded = req
        marks = PlayMarks(st)
        chapters = st.playing.chapters.filter { it.end > it.start || it.start > 0 }.sortedBy { it.start }
        offsetMs = (st.plan.timeline.offsetSeconds * 1000).toLong()
        startSubtitles(st)
        around(st)
        player.prepare()
        player.playWhenReady = play && !away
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

    /** Twice a second: the Skip button, skips the profile asked for, and the Next Up card. */
    private fun watch() {
        watchStall()
        watchSleep()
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
            !waiting -> { bufferingSince = 0L; if (problem == STALLED && player.playbackState == Player.STATE_READY) problem = null }
            bufferingSince == 0L -> bufferingSince = now
            problem == null && now - bufferingSince >= STALL_MS -> { problem = STALLED; loading = false }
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
            if (st == null) { problem = PlayerWords.stopped(e.errorCode); loading = false }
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
    private fun retry() {
        // The player's place counts only once this request's stream is in it; a start that failed leaves the last one there.
        val at = player.currentPosition.takeIf { it > 0 && loaded == request }?.let { it / 1000.0 }
        open(request.copy(startAt = at ?: request.startAt))
    }

    /** Shows the Next Up card once, with the countdown this device asks for. */
    private fun offerNext() {
        val n = next ?: return
        // The viewer asked to stop at the end of this one.
        if (nextUp != null || nextDismissed || sleep == END) return
        nextUp = n
        val seconds = PlayMarks.countdown() ?: return
        countLeft = seconds
        lifecycleScope.launch {
            while (nextUp === n && !nextDismissed) {
                val left = countLeft ?: break
                if (sleep == END) { nextUp = null; countLeft = null; break }
                if (left <= 0) { open(nextRequest(n)); break }
                delay(1000)
                if (player.isPlaying || over) countLeft = left - 1
            }
        }
    }

    /** The next episode from its start, kept out of the history when this one is. */
    private fun nextRequest(n: Item) = PlayRequest(n.id, startAt = 0.0, incognito = request.incognito)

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
        val found = try { findNext() } catch (c: kotlinx.coroutines.CancellationException) { throw c } catch (e: Throwable) { if (asked == request) nextLost = true; return false }
        if (asked != request) return true
        next = found; nextLost = false; nextAsked = true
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

    /** The end of a film closes the player; the end of an episode offers the next. */
    private fun ended() {
        over = true
        if (session == null && local == null) return
        if (sleep == END) { fallAsleep(); return }
        lifecycleScope.launch {
            if (next == null && (!nextAsked || nextLost)) lookForNext()
            val n = next
            when {
                n == null && nextLost -> { problem = NO_NEXT; loading = false }
                n == null -> finish()
                PlayMarks.countdown() != null -> open(nextRequest(n))
                else -> { nextDismissed = false; nextUp = n; countLeft = null }
            }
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
        away = false
        val r = parked ?: return
        parked = null
        open(r, play = false)
    }

    /**
     * Leaving the app pauses the film and gives its stream back to Silo, as the TV app does. Android
     * may end an app out of sight at any moment, without a word to it, and a stream left open counts
     * against the account's few streams at once until Silo times it out. Coming back opens a fresh
     * stream at the same second, paused. Background sound comes in a later version.
     */
    override fun onStop() {
        super.onStop()
        away = true
        locked = false
        player.pause()
        // A file on this phone holds no stream: it stays in the player, and only its place is written down.
        if (local != null) note() else park()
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
        val s = session
        session = null
        reports?.cancel()
        if (local != null) { note(last = true); local = null }
        if (s != null && s.isStarted) {
            val at = player.currentPosition / 1000.0
            graph.scope.launch { withTimeoutOrNull(5_000) { runCatching { s.stop(at, true) } }; graph.playbackEnded() }
        } else graph.playbackEnded()
        if (inFront?.get() === this) inFront = null
        voices.release()
        mediaSession?.release()
        player.release()
        super.onDestroy()
    }

    /** The player's buttons. Each touch starts the hide timer again. */
    private val actions = ChromeActions(
        close = { finish() },
        playPause = {
            touched++
            if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() }
        },
        back = { touched++; player.seekBack(); show("Back ${Roaming.skipBack} s") },
        forward = { touched++; player.seekForward(); show("Forward ${Roaming.skipForward} s") },
        seekTo = { ms ->
            touched++
            val at = ms.coerceIn(0, player.duration.takeIf { d -> d > 0 } ?: Long.MAX_VALUE)
            player.seekTo(at)
            clock = clock.copy(first = at) // now, not at the next read: the thumb would jump back for a moment
        },
        setFill = { f ->
            touched++
            fill = f
            Prefs.choosePictureFit(if (f) "fill" else "fit")
            show(if (f) "Filling the screen" else "Showing the whole picture")
        },
        setSpeed = { v -> touched++; speed = v; player.setPlaybackSpeed(v) },
        next = { touched++; playNext() },
        poke = { touched++ },
        lock = { locked = true; chrome = false; panel = null },
        smallWindow = { goSmall() },
        level = { left, by -> setLevel(left, by) },
        levelDone = { levelJob?.cancel(); levelJob = lifecycleScope.launch { delay(700); level = null } },
        hold = { down ->
            if (down && player.isPlaying) { heldFrom = speed; player.setPlaybackSpeed(2f); show("2× while you hold") }
            else heldFrom?.let { player.setPlaybackSpeed(it); heldFrom = null; flash = null }
        },
    )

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
            .apply { if (android.os.Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(Prefs.smallWindow && player.isPlaying && !locked); setSeamlessResizeEnabled(true) } }.build()
    }

    private fun offerSmallWindow() { if (hasSmall && android.os.Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(smallParams()) } }

    private fun goSmall() {
        panel = null; chrome = false
        val went = hasSmall && runCatching { enterPictureInPictureMode(smallParams()) }.getOrDefault(false)
        if (!went) show("Small windows are off for this app in the phone's settings")
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (android.os.Build.VERSION.SDK_INT < 31 && Prefs.smallWindow && hasSmall && player.isPlaying && problem == null) goSmall()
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
        else if (w != null && !w.off) player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(w.language).build()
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
            TrackChoice(name, now?.trackId == t.trackId) { touched++; wish = TextWish(language = t.language, label = t.label); showSide(t) }
        }
        val inside = if (now == null) streamTracks else streamTracks.map { it.copy(chosen = false) }
        subtitles = listOf(TrackChoice("Off", now == null && inside.none { it.chosen }) { subtitlesOff() }) + inside + files
    }

    /** Asks the server to fetch a found file, then opens the stream again at the same second with it on. */
    private suspend fun fetchSubtitle(r: SubtitleResult) {
        val file = fileId ?: return
        sideBefore = side.map { it.trackId }.toSet()
        graph.catalog.downloadSubtitle(file, r)
        wish = TextWish(language = r.language, newest = true)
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
        if (here) { canFind = false; return }
        lifecycleScope.launch {
            val f = st.playing.fileId
            if (st.playing.trickplayAvailable) runCatching { graph.catalog.trickplay(w.id, f) }.getOrNull()?.let { t -> if (fileId == f) trick = t.copy(sheets = t.sheets.map { s -> s.copy(url = graph.catalog.imageUrl(s.url) ?: s.url) }) }
        }
        lifecycleScope.launch { canFind = runCatching { graph.catalog.subtitleProvidersOn() }.getOrDefault(false) }
    }

    /** Another title from inside the player. The place in this one is saved first, as when it closes. */
    private fun playOther(i: Item) {
        touched++
        open(PlayRequest(i.id, startAt = if (i.isEpisode && i.seriesId == watching?.seriesId && i.played) 0.0 else null, incognito = request.incognito))
    }

    private fun desk() = PlayerDesk(
        item = watching,
        louder = if (voicesOffered) Prefs.louderVoices else null,
        setLouder = { on ->
            touched++
            val ok = voices.set(player.audioSessionId, on)
            if (ok) Prefs.chooseLouderVoices(on) else { voicesOffered = false; Prefs.chooseLouderVoices(false); show("This phone has no such sound effect") }
        },
        delayMs = delayMs, setDelay = { v -> touched++; delayMs = v; renderers.textDelayMs = v },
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
    )

    /** A short line in the middle of the picture for a moment. */
    private fun show(text: String, ms: Long = 1_200) {
        flash = text
        flashJob?.cancel()
        flashJob = lifecycleScope.launch { delay(ms); flash = null }
    }

    /** The Next episode button: the one after this, fetched now if the credits have not fetched it yet. */
    private fun playNext() {
        lifecycleScope.launch {
            if (next == null) lookForNext()
            val n = next
            if (n != null) open(nextRequest(n)) else show(if (nextLost) NO_NEXT else "This is the last episode", 2_500)
        }
    }

    /** The sound and subtitle lists for the sheet, with Off first among the subtitles. */
    private fun readTracks(t: Tracks) {
        fun choices(type: Int): List<TrackChoice> {
            val out = mutableListOf<TrackChoice>()
            val seen = mutableMapOf<String, Int>()
            t.groups.filter { it.type == type }.forEach { g ->
                for (i in 0 until g.length) {
                    if (!g.isTrackSupported(i, true)) continue
                    val described = type == C.TRACK_TYPE_AUDIO && Described.says(g.getTrackFormat(i))
                    var name = trackName(g.getTrackFormat(i), type)
                    val n = (seen[name] ?: 0) + 1
                    seen[name] = n
                    if (n > 1) name = "$name ($n)"
                    out += TrackChoice(name, g.isTrackSelected(i), described) { pickTrack(g, i) }
                }
            }
            return out
        }
        sound = choices(C.TRACK_TYPE_AUDIO)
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
        if (g.type == C.TRACK_TYPE_TEXT) { hideSide(); wish = g.getTrackFormat(i).let { TextWish(language = it.language, label = it.label) } }
        selectTrack(g, i)
    }

    private fun selectTrack(g: Tracks.Group, i: Int) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(g.type, false)
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
            .build()
    }

    private fun subtitlesOff() {
        touched++
        hideSide(); wish = TextWish(off = true); chosenInside = null
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        listSubtitles()
    }

    @Composable
    private fun Screen() {
        val talkBack = remember { (getSystemService(ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true }
        // The controls hide while the film plays and nobody touches them. A screen reader keeps them.
        LaunchedEffect(chrome, playing, panel, touched) {
            if (chrome && playing && panel == null && !talkBack) { delay(HIDE_MS); chrome = false }
        }
        LaunchedEffect(chrome, panel) {
            while (chrome || panel != null) {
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
        val state = ChromeState(
            title = ep?.seriesTitle ?: title,
            detail = listOfNotNull(ep?.episodeLabel, ep?.title?.takeIf { it.isNotBlank() && ep.seriesTitle != null }, ends).joinToString("  ·  ").ifBlank { null },
            playing = playing, loading = loading || buffering,
            positionMs = pos, durationMs = dur, bufferedMs = buf, fill = fill, speed = speed,
            backSeconds = Roaming.skipBack, forwardSeconds = Roaming.skipForward, episode = ep?.seriesId != null, chapters = chapters,
            sleep = when (sleep) { null -> null; END -> "At the end"; else -> sleepLeft?.let { SleepTimer.label(it) } },
            faces = faces, trick = trick, trickOffsetMs = offsetMs, picture = { graph.catalog.imageUrl(it) }, smallWindow = hasSmall,
            others = local == null && request.channelId == null && request.shuffleId == null,
        )
        // A wait that lasts gets words, so nobody wonders whether the app hangs.
        var waited by remember { mutableStateOf(0) }
        LaunchedEffect(loading || buffering, problem) {
            waited = 0
            if ((loading || buffering) && problem == null) { delay(5_000); waited = 1; if (loading) { delay(20_000); waited = 2 } }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = this@PlayerActivity.player
                        useController = false
                        keepScreenOn = true
                        resizeMode = resize(fill)
                        // Media3 draws subtitles inside the picture's frame, and Fill makes that frame taller
                        // than the screen: the last line would be cut off. They get a layer of their own.
                        subtitleView?.visibility = android.view.View.GONE
                    }
                },
                update = { it.resizeMode = resize(fill) },
                modifier = Modifier.fillMaxSize(),
            )
            // The film's own artwork while the stream starts, giving way to the first picture in half a second.
            androidx.compose.animation.AnimatedVisibility(!shown && art != null && problem == null, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(500))) {
                Box(Modifier.fillMaxSize()) {
                    app.aurora.touch.Art(art, "", Modifier.fillMaxSize(), placeholder = Color.Black)
                    Box(Modifier.fillMaxSize().background(Color(0x8C000000)))
                }
            }
            AndroidView(
                factory = { ctx -> SubtitleView(ctx) },
                update = {
                    SubtitleLook.dress(it, small)
                    val low = SubtitleLook.bottom(Prefs.subHeight)
                    it.setBottomPaddingFraction(if (chrome && panel == null) maxOf(0.3f, low) else low)
                    // With the timing or look sheet open and no line on screen, a sample shows what the change does.
                    val lines = if (sideNow != null) sideCues else cues.cues
                    it.setCues(if (lines.isEmpty() && panel == ChromePanel.Look) SubtitleLook.sample else lines)
                },
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize()
                    .pictureGestures({ fill }, toggle = { chrome = !chrome; touched++ }, actions)
                    .semantics {
                        contentDescription = "Video"
                        onClick(label = if (chrome) "Hide the controls" else "Show the controls") { chrome = !chrome; true }
                    },
            )
            // The timer takes the light down before it stops the film.
            sleepLeft?.let { left -> SleepTimer.dim(left).takeIf { it > 0f }?.let { d -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = d * 0.85f))) } }
            // In the small window Android draws the only controls.
            if (small) return@Box
            if (problem == null) PlayerControls(state, chrome && !locked, actions) { p -> panel = p; touched++ }
            if ((loading || buffering) && !chrome && problem == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            if (waited > 0 && local == null && problem == null && (loading || buffering)) Column(
                Modifier.align(Alignment.Center).padding(top = 176.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                T(when { waited == 2 -> "Still preparing. A large file takes a while."; loading -> "Your server is preparing this"; else -> "Waiting for your server" }, Type.label, color = G.ink, align = TextAlign.Center, shadow = true)
                if (waited == 2) PillButton("Try again", onClick = { retry() })
            }
            Flash(flash, Modifier.align(Alignment.Center).padding(bottom = 140.dp))
            level?.let { (left, v) -> LevelBar(left, v, Modifier.align(if (left) Alignment.CenterEnd else Alignment.CenterStart).safeDrawingPadding().padding(24.dp)) }
            sleepLeft?.takeIf { it < SleepTimer.FADE_SECONDS * 1000L }?.let {
                PillButton("Keep watching", primary = true, onClick = { chooseSleep(null) }, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = CLEAR_OF_BAR))
            }
            if (!locked) skip?.let { m ->
                PillButton(
                    PlayMarks.label(m.kind), primary = true,
                    onClick = { player.seekTo((m.end * 1000).toLong()); skip = null },
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = CLEAR_OF_BAR),
                )
            }
            if (!locked) undo?.let { m ->
                Row(
                    Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 24.dp, bottom = CLEAR_OF_BAR)
                        .clip(RoundedCornerShape(G.rCard)).background(G.surface.copy(alpha = 0.92f)).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    T(PlayMarks.skippedLabel(m.kind), Type.label, color = G.ink)
                    PillButton(PlayMarks.undoLabel(m.kind), onClick = { player.seekTo((m.start * 1000).toLong()); undo = null })
                }
            }
            nextUp?.takeIf { !nextDismissed && !locked }?.let { n ->
                Column(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = CLEAR_OF_BAR).widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(G.rPanel)).background(G.surface.copy(alpha = 0.95f)).padding(24.dp),
                ) {
                    T(countLeft?.let { "Next episode in $it" } ?: "Up next", Type.meta, color = G.inkDim)
                    T(heading(n, n.title), Type.lead, color = G.ink, maxLines = 2)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton("Play next episode", primary = true, onClick = { open(nextRequest(n)) })
                        PillButton(if (over) "Close" else "Hide", onClick = {
                            if (over) finish() else { nextDismissed = true; countLeft = null }
                        })
                    }
                }
            }
            panel?.let { p -> PlayerPanel(p, state, actions, { panel = it; touched++ }, sound, subtitles, desk()) }
            if (locked) LockLayer { locked = false; chrome = true; touched++ }
            if (slept) Asleep()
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
                        PillButton("Close", onClick = { finish() })
                    }
                }
            }
        }
    }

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
                PillButton("Close", onClick = { finish() })
            }
        }
    }

    private fun resize(fill: Boolean) = if (fill) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT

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
