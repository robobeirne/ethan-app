@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import app.aurora.touch.design.G
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.PlayerView
import app.aurora.silo.Item
import app.aurora.silo.PlayRequest
import app.aurora.silo.PlaybackSession
import app.aurora.silo.PlaybackUnavailable
import app.aurora.silo.ReportOutcome
import app.aurora.silo.StartedPlayback
import app.aurora.touch.TouchTheme
import app.aurora.touch.PlayMarks
import app.aurora.touch.Roaming
import app.aurora.silo.MarkerSegment
import app.aurora.touch.failureText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The player: Media3 with the FFmpeg sound decoder, as on the Fire TV, and Silo's playback session
 * from the shared core. Media3's own touch controls give play, seek, sound and subtitle tracks.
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
        val CLEAR_OF_BAR = 96.dp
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
    private var reports: Job? = null
    private var title by mutableStateOf("")
    private var problem by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(true)
    private var chrome by mutableStateOf(true)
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        title = intent.getStringExtra(TITLE).orEmpty()

        val renderers = DefaultRenderersFactory(this)
            // The FFmpeg decoder comes after the phone's own, for TrueHD, DTS and other sound the phone cannot decode.
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        player = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(OkHttpDataSource.Factory(graph.http)))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true) // headphones out: pause, as every phone player does
            // The profile's own intervals, as Silo keeps them for every device.
            .setSeekBackIncrementMs(Roaming.skipBack * 1000L).setSeekForwardIncrementMs(Roaming.skipForward * 1000L)
            .build()
        mediaSession = runCatching { MediaSession.Builder(this, player).setId(BuildConfig.BRAND_KEY + "-phone").build() }.getOrNull()
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) loading = false
                if (state == Player.STATE_ENDED) ended()
            }
            override fun onPlayerError(error: PlaybackException) {
                problem = "This video stopped: ${error.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')}."
                loading = false
            }
        })

        setContent {
            TouchTheme {
                BackHandler { finish() }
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
        parked?.let { r -> intent(this, title, r).extras?.let { outState.putBundle(PARKED, it) } }
    }

    /** Starts a Silo session for [req] and hands its stream to the player. */
    private fun open(req: PlayRequest, play: Boolean = true) {
        problem = null; loading = true; nextUp = null; next = null; nextAsked = false; nextDismissed = false; countLeft = null; over = false
        skip = null; undo = null; marks = null; request = req; bufferingSince = 0L
        lifecycleScope.launch {
            closeSession()
            val profile = graph.store.profile
            if (profile == null) { problem = "Choose a profile first."; loading = false; return@launch }
            val s = PlaybackSession(graph.silo, graph.silo, PhoneCapabilities.measure(this@PlayerActivity, BuildConfig.VERSION_NAME), profile)
            session = s
            try {
                val st = s.start(req)
                title = heading(st.watch, title)
                load(req, st, play)
            } catch (e: PlaybackUnavailable) {
                problem = e.message; loading = false
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                problem = failureText(e); loading = false
            }
        }
    }

    private fun load(req: PlayRequest, st: StartedPlayback, play: Boolean = true) {
        val hls = st.plan.stream.protocol.contains("hls") || st.url.contains(".m3u8")
        val item = MediaItem.Builder().setUri(st.url).apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
        player.setMediaItem(item, (PlayMarks.startSeconds(req, st) * 1000).toLong().coerceAtLeast(0))
        loaded = req
        marks = PlayMarks(st)
        player.prepare()
        val inSight = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        player.playWhenReady = play && inSight
        reports?.cancel()
        reports = lifecycleScope.launch {
            while (isActive) {
                delay(REPORT_EVERY_MS)
                val s = session ?: break
                if (s.report(player.currentPosition / 1000.0, !player.isPlaying) == ReportOutcome.Ended) break
            }
        }
        lifecycleScope.launch { runCatching { session?.firstFrame(null) } }
        watcher?.cancel()
        watcher = lifecycleScope.launch { while (isActive) { delay(500); watch() } }
        // The viewer left while the stream was starting: give it straight back.
        if (!inSight) park()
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
            val s = session ?: return
            lifecycleScope.launch { next = runCatching { s.nextEpisode() }.getOrNull(); offerNext() }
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

    /** The end of a film closes the player; the end of an episode offers the next. */
    private fun ended() {
        over = true
        val s = session ?: return
        lifecycleScope.launch {
            val n = next ?: if (nextAsked) null else s.nextEpisode().also { next = it; nextAsked = true }
            when {
                n == null -> finish()
                PlayMarks.countdown() != null -> open(nextRequest(n))
                else -> { nextDismissed = false; nextUp = n; countLeft = null }
            }
        }
    }

    /** Tells Silo the stream is over, even when the screen is already gone. The account's stream count depends on it. */
    private suspend fun closeSession() {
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
        player.pause()
        park()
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
        if (s != null && s.isStarted) {
            val at = player.currentPosition / 1000.0
            graph.scope.launch { withTimeoutOrNull(5_000) { runCatching { s.stop(at, true) } }; graph.playbackEnded() }
        } else graph.playbackEnded()
        mediaSession?.release()
        player.release()
        super.onDestroy()
    }

    @Composable
    private fun Screen() {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = this@PlayerActivity.player
                        setShowSubtitleButton(true)
                        setShowNextButton(false)
                        setShowPreviousButton(false)
                        keepScreenOn = true
                        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> chrome = v == android.view.View.VISIBLE })
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (chrome || problem != null) Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .safeDrawingPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close the player", tint = Color.White) }
                Text(title, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (loading && problem == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = G.accent)
            problem?.let { p ->
                Column(
                    Modifier.align(Alignment.Center).widthIn(max = 480.dp).background(G.surface.copy(alpha = 0.95f)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(p, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { retry() }) { Text("Try again") }
                        OutlinedButton(onClick = { finish() }) { Text("Close") }
                    }
                }
            }
            skip?.let { m ->
                Button(
                    onClick = { player.seekTo((m.end * 1000).toLong()); skip = null },
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 24.dp, bottom = CLEAR_OF_BAR),
                ) { Text(PlayMarks.label(m.kind)) }
            }
            undo?.let { m ->
                Row(
                    Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 24.dp, bottom = CLEAR_OF_BAR)
                        .background(G.surface.copy(alpha = 0.92f)).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(PlayMarks.skippedLabel(m.kind), color = Color.White)
                    OutlinedButton(onClick = { player.seekTo((m.start * 1000).toLong()); undo = null }) { Text(PlayMarks.undoLabel(m.kind)) }
                }
            }
            nextUp?.takeIf { !nextDismissed }?.let { n ->
                Column(
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(24.dp).widthIn(max = 420.dp)
                        .background(G.surface.copy(alpha = 0.95f)).padding(20.dp),
                ) {
                    Text(countLeft?.let { "Next episode in $it" } ?: "Up next", color = G.inkDim)
                    Text(heading(n, n.title), color = Color.White, fontSize = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { open(nextRequest(n)) }) { Text("Play next episode") }
                        OutlinedButton(onClick = {
                            if (over) finish() else { nextDismissed = true; countLeft = null }
                        }) { Text(if (over) "Close" else "Hide") }
                    }
                }
            }
        }
    }
}
