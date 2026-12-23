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
import app.aurora.silo.episodeAfter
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

        /** Every part of [request] rides in the intent: a version picked by hand, a shuffle, a channel and incognito included. */
        fun intent(context: Context, title: String, request: PlayRequest): Intent = Intent(context, PlayerActivity::class.java)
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

    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private var session: PlaybackSession? = null
    /** Set while a title kept on this phone plays: no server and no stream, only the file. */
    private var local: LocalPlayback? = null
    private var reports: Job? = null
    private var title by mutableStateOf("")
    private var problem by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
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
        fill = Prefs.pictureFit == "fill"

        val renderers = DefaultRenderersFactory(this)
            // The FFmpeg decoder comes after the phone's own, for TrueHD, DTS and other sound the phone cannot decode.
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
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
            override fun onCues(cueGroup: CueGroup) { cues = cueGroup }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onTracksChanged(tracks: Tracks) { readTracks(tracks) }
            override fun onPlayerError(error: PlaybackException) {
                problem = "This video stopped: ${error.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')}."
                loading = false
            }
        })

        setContent {
            TouchTheme {
                BackHandler { if (panel != null) panel = null else finish() }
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

    /** Starts a Silo session for [req] and hands its stream to the player. */
    private fun open(req: PlayRequest, play: Boolean = true) {
        problem = null; loading = true; nextUp = null; next = null; nextAsked = false; nextDismissed = false; countLeft = null; over = false
        skip = null; undo = null; marks = null; request = req; bufferingSince = 0L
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
            lifecycleScope.launch { next = findNext(); offerNext() }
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

    /** Opens the stream again where it was: the same title, version, tracks and incognito choice. */
    private fun retry() {
        // The player's place counts only once this request's stream is in it; a start that failed leaves the last one there.
        val at = player.currentPosition.takeIf { it > 0 && loaded == request }?.let { it / 1000.0 }
        open(request.copy(startAt = at ?: request.startAt))
    }

    /** Shows the Next Up card once, with the countdown this device asks for. */
    private fun offerNext() {
        val n = next ?: return
        if (nextUp != null || nextDismissed) return
        nextUp = n
        val seconds = PlayMarks.countdown() ?: return
        countLeft = seconds
        lifecycleScope.launch {
            while (nextUp === n && !nextDismissed) {
                val left = countLeft ?: break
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
            return withTimeoutOrNull(5_000) { graph.silo.episodeAfter(l.started.watch) }
        }
        return session?.let { s -> runCatching { s.nextEpisode() }.getOrNull() }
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
        lifecycleScope.launch {
            val n = next ?: if (nextAsked) null else findNext().also { next = it; nextAsked = true }
            when {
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
    )

    /** A short line in the middle of the picture for a moment. */
    private fun show(text: String) {
        flash = text
        flashJob?.cancel()
        flashJob = lifecycleScope.launch { delay(1_200); flash = null }
    }

    /** The Next episode button: the one after this, fetched now if the credits have not fetched it yet. */
    private fun playNext() {
        lifecycleScope.launch {
            val n = next ?: findNext()?.also { next = it; nextAsked = true }
            if (n != null) open(nextRequest(n)) else show("This is the last episode")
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
                    var name = trackName(g.getTrackFormat(i), type)
                    val n = (seen[name] ?: 0) + 1
                    seen[name] = n
                    if (n > 1) name = "$name ($n)"
                    out += TrackChoice(name, g.isTrackSelected(i)) { pickTrack(g, i) }
                }
            }
            return out
        }
        sound = choices(C.TRACK_TYPE_AUDIO)
        val text = choices(C.TRACK_TYPE_TEXT)
        subtitles = listOf(TrackChoice("Off", text.none { it.chosen }) { subtitlesOff() }) + text
    }

    private fun pickTrack(g: Tracks.Group, i: Int) {
        touched++
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(g.type, false)
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i))
            .build()
    }

    private fun subtitlesOff() {
        touched++
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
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
            backSeconds = Roaming.skipBack, forwardSeconds = Roaming.skipForward, episode = ep != null, chapters = chapters,
        )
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
            AndroidView(
                factory = { ctx -> SubtitleView(ctx).apply { setUserDefaultStyle(); setUserDefaultTextSize() } },
                update = {
                    it.setBottomPaddingFraction(if (chrome && panel == null) 0.3f else SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION)
                    it.setCues(cues.cues)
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
            if (problem == null) PlayerControls(state, chrome, actions) { p -> panel = p; touched++ }
            if ((loading || buffering) && !chrome && problem == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = G.accent)
            Flash(flash, Modifier.align(Alignment.Center).padding(bottom = 140.dp))
            skip?.let { m ->
                PillButton(
                    PlayMarks.label(m.kind), primary = true,
                    onClick = { player.seekTo((m.end * 1000).toLong()); skip = null },
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = CLEAR_OF_BAR),
                )
            }
            undo?.let { m ->
                Row(
                    Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 24.dp, bottom = CLEAR_OF_BAR)
                        .clip(RoundedCornerShape(12.dp)).background(G.surface.copy(alpha = 0.92f)).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    T(PlayMarks.skippedLabel(m.kind), Type.label, color = G.ink)
                    PillButton(PlayMarks.undoLabel(m.kind), onClick = { player.seekTo((m.start * 1000).toLong()); undo = null })
                }
            }
            nextUp?.takeIf { !nextDismissed }?.let { n ->
                Column(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = CLEAR_OF_BAR).widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(16.dp)).background(G.surface.copy(alpha = 0.95f)).padding(20.dp),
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
            panel?.let { p -> PlayerPanel(p, state, actions, { panel = it; touched++ }, sound, subtitles) }
            problem?.let { p ->
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 480.dp)
                        .clip(RoundedCornerShape(16.dp)).background(G.surface.copy(alpha = 0.97f)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    T(p, Type.body, color = G.ink, align = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton("Try again", primary = true, onClick = { retry() })
                        PillButton("Close", onClick = { finish() })
                    }
                }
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
