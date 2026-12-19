@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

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
import app.aurora.touch.Sky
import app.aurora.touch.TouchTheme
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
        /** Seconds between progress reports, as the TV app sends them. */
        const val REPORT_EVERY_MS = 10_000L

        fun intent(context: Context, title: String, request: PlayRequest): Intent = Intent(context, PlayerActivity::class.java)
            .putExtra(ID, request.contentId).putExtra(TITLE, title)
            .apply { request.startAt?.let { putExtra(START, it) } }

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
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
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
        open(PlayRequest(intent.getStringExtra(ID).orEmpty(), startAt = if (intent.hasExtra(START)) intent.getDoubleExtra(START, 0.0) else null))
    }

    /** Starts a Silo session for [req] and hands its stream to the player. */
    private fun open(req: PlayRequest) {
        problem = null; loading = true; nextUp = null
        lifecycleScope.launch {
            closeSession()
            val profile = graph.store.profile
            if (profile == null) { problem = "Choose a profile first."; loading = false; return@launch }
            val s = PlaybackSession(graph.silo, graph.silo, PhoneCapabilities.measure(this@PlayerActivity, BuildConfig.VERSION_NAME), profile)
            session = s
            try {
                val st = s.start(req)
                title = heading(st.watch, title)
                load(st)
            } catch (e: PlaybackUnavailable) {
                problem = e.message; loading = false
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                problem = failureText(e); loading = false
            }
        }
    }

    private fun load(st: StartedPlayback) {
        val hls = st.plan.stream.protocol.contains("hls") || st.url.contains(".m3u8")
        val item = MediaItem.Builder().setUri(st.url).apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }.build()
        player.setMediaItem(item, (st.playerStartSeconds * 1000).toLong().coerceAtLeast(0))
        player.prepare()
        player.play()
        reports?.cancel()
        reports = lifecycleScope.launch {
            while (isActive) {
                delay(REPORT_EVERY_MS)
                val s = session ?: break
                if (s.report(player.currentPosition / 1000.0, !player.isPlaying) == ReportOutcome.Ended) break
            }
        }
        lifecycleScope.launch { runCatching { session?.firstFrame(null) } }
    }

    /** The end of a film closes the player; the end of an episode offers the next. */
    private fun ended() {
        val s = session ?: return
        lifecycleScope.launch {
            val next = s.nextEpisode()
            if (next == null) finish() else nextUp = next
        }
    }

    /** Tells Silo the stream is over, even when the screen is already gone. The account's stream count depends on it. */
    private suspend fun closeSession() {
        val s = session ?: return
        session = null
        reports?.cancel()
        if (!s.isStarted) return
        val at = player.currentPosition / 1000.0
        val paused = !player.isPlaying
        withContext(NonCancellable) { withTimeoutOrNull(3_000) { runCatching { s.stop(at, paused) } } }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app pauses the film. Background sound comes in a later version.
        player.pause()
        val s = session
        if (s != null && s.isStarted) graph.scope.launch { s.report(player.currentPosition / 1000.0, true) }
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
            if (loading && problem == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Sky.green)
            problem?.let { p ->
                Column(
                    Modifier.align(Alignment.Center).widthIn(max = 480.dp).background(Sky.surface.copy(alpha = 0.95f)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(p, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { open(PlayRequest(intent.getStringExtra(ID).orEmpty(), startAt = player.currentPosition.takeIf { it > 0 }?.let { it / 1000.0 })) }) { Text("Try again") }
                        OutlinedButton(onClick = { finish() }) { Text("Close") }
                    }
                }
            }
            nextUp?.let { n ->
                Column(
                    Modifier.align(Alignment.Center).widthIn(max = 480.dp).background(Sky.surface.copy(alpha = 0.95f)).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Up next", color = Sky.soft)
                    Text(heading(n, n.title), color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { open(PlayRequest(n.id, startAt = 0.0)) }) { Text("Play next episode") }
                        OutlinedButton(onClick = { finish() }) { Text("Close") }
                    }
                }
            }
        }
    }
}
