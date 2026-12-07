package app.ethan.tv.ui.player

import app.ethan.tv.ui.components.focusSoon
import android.view.KeyEvent as AKey
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import app.ethan.silo.Catalog
import app.ethan.silo.Item
import app.ethan.silo.PlayRequest
import app.ethan.silo.PlaybackSession
import app.ethan.silo.StartedPlayback
import app.ethan.silo.SubtitleTrack
import app.ethan.silo.TimeRange
import app.ethan.silo.Trickplay
import app.ethan.tv.LocalGraph
import app.ethan.tv.ui.components.Art
import app.ethan.tv.ui.components.Focusable
import app.ethan.tv.ui.components.Gap
import app.ethan.tv.ui.components.Icon
import app.ethan.tv.ui.components.Icons
import app.ethan.tv.ui.components.PillButton
import app.ethan.tv.ui.components.Spinner
import app.ethan.tv.ui.components.TitleArt
import app.ethan.tv.ui.components.friendly
import app.ethan.tv.ui.nav.LocalNav
import app.ethan.tv.ui.theme.G
import app.ethan.tv.ui.theme.T
import app.ethan.tv.ui.theme.Type
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val HIDE_AFTER_MS = 5_000L
/** "Still watching?" needs this many episodes in a row as well as the profile's quiet time. */
private const val STILL_WATCHING_AFTER = 2

private enum class Panel { None, Audio, Speed, Episodes, Chapters, FindSubs }

private sealed interface Phase {
    data object Loading : Phase
    data object Playing : Phase
    data class Failed(val message: String) : Phase
    data object StillWatching : Phase
}

@Composable
fun PlayerScreen(initial: PlayRequest) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = graph.store.profile
    val settings = graph.settings

    var req by remember { mutableStateOf(initial) }
    var phase by remember { mutableStateOf<Phase>(Phase.Loading) }
    var engine by remember { mutableStateOf<Engine?>(null) }
    var session by remember { mutableStateOf<PlaybackSession?>(null) }
    var started by remember { mutableStateOf<StartedPlayback?>(null) }
    var watch by remember { mutableStateOf<Item?>(null) }
    var next by remember { mutableStateOf<Item?>(null) }
    var trick by remember { mutableStateOf<Trickplay?>(null) }
    var subtitle by remember { mutableStateOf<SubtitleTrack?>(null) }

    var controls by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(Panel.None) }
    var lastInput by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var scrubSec by remember { mutableStateOf<Double?>(null) }
    var postPlayDismissed by remember { mutableStateOf(false) }
    var autoplays by remember { mutableIntStateOf(0) }
    val skipped = remember { mutableStateMapOf<String, Boolean>() }
    var subStyle by remember { mutableStateOf<app.ethan.silo.SubtitleStyle?>(null) }
    var subsOnline by remember { mutableStateOf(false) }
    var wantSubLanguage by remember { mutableStateOf<String?>(null) }
    var modeNote by remember { mutableStateOf<String?>(null) }

    val playFocus = remember { FocusRequester() }
    val scrubFocus = remember { FocusRequester() }
    val skipFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }

    // ---------------------------------------------------------------- time, in source seconds
    fun offset(): Double = started?.plan?.timeline?.offsetSeconds ?: 0.0
    fun srcPos(): Double = (engine?.positionMs ?: 0L) / 1000.0 + offset()
    fun srcDuration(): Double = started?.plan?.source?.durationSeconds ?: started?.version?.durationSeconds
        ?: watch?.totalSeconds?.takeIf { it > 0 } ?: ((engine?.durationMs ?: 0L) / 1000.0 + offset())

    fun report(paused: Boolean) {
        val e = engine ?: return
        if (graph.demo) { watch?.let { graph.demoCatalog.recordPosition(it.id, srcPos()) }; return }
        val s = session ?: return
        val p = e.positionMs / 1000.0
        scope.launch { s.report(p, paused) }
    }

    fun finishSession() {
        val e = engine ?: return
        val pos = srcPos()
        if (graph.demo) watch?.let { graph.demoCatalog.recordPosition(it.id, pos) }
        val s = session
        val playerSec = e.positionMs / 1000.0
        val paused = !e.playing
        if (s != null) graph.scope.launch { s.stop(playerSec, paused) }
        e.release()
        engine = null; session = null
    }

    fun seekSource(target: Double) {
        val t = target.coerceIn(0.0, (srcDuration() - 1).coerceAtLeast(0.0))
        val s = session
        if (s != null && s.needsRestartFor(t)) {
            // The transcode does not hold this point yet: open a new session there.
            req = req.copy(startAt = t)
            return
        }
        engine?.seekTo(((t - offset()) * 1000).toLong())
        report(engine?.playing != true)
    }

    fun touch() { lastInput = System.currentTimeMillis(); autoplays = 0 }

    // ---------------------------------------------------------------- start or restart
    LaunchedEffect(req) {
        finishSession()
        phase = Phase.Loading
        postPlayDismissed = false
        skipped.clear()
        try {
            if (graph.demo) {
                val w = graph.catalog.watch(req.contentId)
                watch = w; started = null
                val startSec = req.startAt ?: if (w.played || w.resumeSeconds <= 0) 0.0 else (w.resumeSeconds - settings.resumeRewind).coerceAtLeast(0.0)
                engine = DemoEngine(w.stillUrl ?: w.backdropUrl ?: w.seriesBackdropUrl, (w.totalSeconds * 1000).toLong(), (startSec * 1000).toLong(), scope)
            } else {
                val p = profile ?: throw IllegalStateException("Pick a profile first.")
                val s = PlaybackSession(graph.catalog, graph.playback, graph.device, p)
                // Resume a few seconds early, as the profile asks.
                val pre = if (req.startAt == null && settings.resumeRewind > 0) runCatching { graph.catalog.watch(req.contentId) }.getOrNull() else null
                val resumeAt = pre?.takeIf { !it.played && it.resumeSeconds > settings.resumeRewind }?.let { it.resumeSeconds - settings.resumeRewind }
                val st = if (resumeAt != null) s.start(req.copy(startAt = resumeAt), pre) else s.start(req)
                session = s; started = st; watch = st.watch
                val inv = st.plan.subtitle?.inventory.orEmpty()
                val sidecars = inv.filter { it.delivery == "sidecar" && it.url != null }.map { it to graph.playback.streamUrl(it.url!!) }
                val chosen = st.plan.subtitle?.takeIf { it.mode != "off" && it.mode != "burn_in" }?.trackId?.let { id -> inv.firstOrNull { it.trackId == id } }
                // A subtitle just fetched from a provider: pick the newest track in its language.
                val fetched = wantSubLanguage?.let { lang -> inv.lastOrNull { it.language?.startsWith(lang.take(2), ignoreCase = true) == true } }
                wantSubLanguage = null
                subtitle = if (req.subtitleTrackIndex == -1) null else fetched ?: chosen ?: subtitle
                val hls = st.plan.stream.protocol.contains("hls") || st.url.contains(".m3u8")
                engine = ExoEngine(context, graph.http, st.url, hls, sidecars, (st.playerStartSeconds * 1000).toLong(), subtitle)
            }
            subStyle?.let { engine?.applySubtitleStyle(it) }
            phase = Phase.Playing
            controls = true; touch()
            val w = watch!!
            next = nextEpisodeOf(graph.catalog, w)
            trick = started?.version?.takeIf { it.trickplayAvailable }?.let { v -> runCatching { graph.catalog.trickplay(w.id, v.fileId) }.getOrNull() }
        } catch (c: CancellationException) { throw c } catch (e: Exception) {
            phase = Phase.Failed(friendly(e))
        }
    }

    LaunchedEffect(Unit) {
        subStyle = runCatching { graph.catalog.subtitleStyle() }.getOrNull()?.also { engine?.applySubtitleStyle(it) }
        subsOnline = runCatching { graph.catalog.subtitleProvidersOn() }.getOrDefault(false)
    }
    // Match the TV's frame rate to the film's, once the stream reports it.
    val activity = context as? android.app.Activity
    LaunchedEffect(engine?.videoFrameRate, settings.matchFrameRate) {
        val fps = engine?.videoFrameRate ?: return@LaunchedEffect
        if (settings.matchFrameRate == "off" || activity == null) return@LaunchedEffect
        modeNote = DisplayMatch.apply(activity, fps, engine?.videoHeight, settings.matchFrameRate == "rate_res")
        if (modeNote != null) { delay(4000); modeNote = null }
    }
    DisposableEffect(Unit) { onDispose { activity?.let { DisplayMatch.restore(it) } } }

    // ---------------------------------------------------------------- clocks
    LaunchedEffect(engine) {
        val e = engine ?: return@LaunchedEffect
        var sinceReport = 0
        while (isActive) {
            delay(250)
            e.tick()
            if (++sinceReport >= 40 && e.playing) { sinceReport = 0; report(false) } // every ten seconds
            e.error?.let { if (phase == Phase.Playing) phase = Phase.Failed(it) }
        }
    }
    LaunchedEffect(engine?.playing) { if (engine != null) report(engine?.playing != true) }
    LaunchedEffect(controls, lastInput, engine?.playing, panel, scrubSec) {
        if (controls && engine?.playing == true && panel == Panel.None && scrubSec == null) { delay(HIDE_AFTER_MS); controls = false }
    }
    DisposableEffect(Unit) { onDispose { finishSession() } }
    // Leaving the app ends the session cleanly; Fire TV may reclaim memory while away.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { engine?.pause(); finishSession(); nav.back() }

    // ---------------------------------------------------------------- segments and post-play
    val e = engine
    val w = watch
    val pos = if (e != null) e.positionMs / 1000.0 + offset() else 0.0
    val version = started?.version
    fun seg(v: TimeRange?, fallback: TimeRange?) = v ?: fallback
    val intro = seg(version?.intro, w?.intro)
    val recap = seg(version?.recap, w?.recap)
    val credits = seg(version?.credits, w?.credits)
    val skip: Pair<String, TimeRange>? = when {
        intro != null && pos >= intro.start && pos < intro.end - 2 -> "Skip Intro" to intro
        recap != null && pos >= recap.start && pos < recap.end - 2 -> "Skip Recap" to recap
        else -> null
    }
    val dur = if (w != null) srcDuration() else 0.0
    val chapters = (version ?: w?.versions?.firstOrNull())?.chapters.orEmpty().filter { it.end > it.start }
    // With "keep credits" the next-episode card waits for the last seconds, so post-credit scenes play out.
    val inCredits = dur > 0 && if (settings.keepCredits) pos >= dur - 12 else (credits?.let { pos >= it.start } ?: (pos >= dur - 30))
    val postPlay = next != null && inCredits && !postPlayDismissed && phase == Phase.Playing

    // Auto-skip, as the profile asks.
    LaunchedEffect(skip?.first) {
        val sk = skip ?: return@LaunchedEffect
        val auto = if (sk.first == "Skip Intro") settings.skipIntro == "auto" || profile?.autoSkipIntro == true
        else settings.skipRecap == "auto" || profile?.autoSkipRecap == true
        if (auto && skipped[sk.first] != true) { skipped[sk.first] = true; seekSource(sk.second.end) }
    }
    LaunchedEffect(skip != null, controls) { if (skip != null && !controls) skipFocus.focusSoon() }

    fun playNext(auto: Boolean) {
        val n = next ?: return
        val hours = settings.stillWatchingHours
        if (auto && hours > 0 && autoplays + 1 >= STILL_WATCHING_AFTER && System.currentTimeMillis() - lastInput > hours * 3_600_000L) {
            engine?.pause(); phase = Phase.StillWatching; return
        }
        if (auto) autoplays++ else touch()
        req = PlayRequest(n.id)
    }

    // Ended: play on or go back to where the person came from.
    LaunchedEffect(e?.ended) {
        if (e?.ended == true) { if (next != null && !postPlayDismissed) playNext(true) else nav.back() }
    }

    // ---------------------------------------------------------------- keys
    val rootFocus = remember { FocusRequester() }
    fun showControls(focusScrub: Boolean = false) {
        controls = true; touch()
        scope.launch { delay(16); (if (focusScrub) scrubFocus else playFocus).focusSoon() }
    }
    fun togglePause() {
        val en = engine ?: return
        if (en.playing) en.pause() else en.play()
        touch()
    }

    BackHandler(enabled = panel != Panel.None || controls || scrubSec != null) {
        when {
            panel != Panel.None -> { panel = Panel.None; showControls() }
            scrubSec != null -> { scrubSec = null }
            else -> { controls = false; runCatching { rootFocus.requestFocus() } }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = ev.key.nativeKeyCode
                touch()
                when (code) {
                    AKey.KEYCODE_MEDIA_PLAY_PAUSE, AKey.KEYCODE_MEDIA_PLAY, AKey.KEYCODE_MEDIA_PAUSE -> { togglePause(); if (!controls) showControls(); true }
                    AKey.KEYCODE_MEDIA_FAST_FORWARD, AKey.KEYCODE_MEDIA_REWIND -> {
                        val step = if (code == AKey.KEYCODE_MEDIA_FAST_FORWARD) 10.0 else -10.0
                        scrubSec = ((scrubSec ?: srcPos()) + step).coerceIn(0.0, srcDuration()); showControls(focusScrub = true); true
                    }
                    else -> if (!controls && phase == Phase.Playing && !postPlay) {
                        when (code) {
                            AKey.KEYCODE_DPAD_LEFT, AKey.KEYCODE_DPAD_RIGHT -> {
                                // Netflix-style: left or right from a clean screen starts scrubbing.
                                scrubSec = (srcPos() + if (code == AKey.KEYCODE_DPAD_RIGHT) 10.0 else -10.0).coerceIn(0.0, srcDuration())
                                showControls(focusScrub = true); true
                            }
                            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER, AKey.KEYCODE_NUMPAD_ENTER -> {
                                if (skip != null) false else { togglePause(); showControls(); true }
                            }
                            AKey.KEYCODE_DPAD_UP, AKey.KEYCODE_DPAD_DOWN, AKey.KEYCODE_MENU -> { if (skip == null) { showControls(); true } else false }
                            else -> false
                        }
                    } else false
                }
            }
            .focusRequester(rootFocus).focusable(),
    ) {
        e?.Surface(Modifier.fillMaxSize())

        when (val ph = phase) {
            Phase.Loading -> LoadingCurtain(w)
            is Phase.Failed -> FailedCurtain(w, ph.message, onRetry = { req = req.copy(startAt = if (engine != null) srcPos() else req.startAt) }, onBack = { nav.back() })
            Phase.StillWatching -> StillWatching(w, onContinue = { touch(); phase = Phase.Playing; req = PlayRequest(next!!.id) }, onBack = { nav.back() })
            Phase.Playing -> Unit
        }

        if (e != null && w != null && phase == Phase.Playing) {
            if (e.buffering && !controls) Box(Modifier.align(Alignment.Center)) { Spinner(44.dp) }

            AnimatedVisibility(controls && panel == Panel.None, enter = fadeIn(tween(G.fast)), exit = fadeOut(tween(G.normal))) {
                Controls(
                    w = w, e = e, pos = pos, dur = dur, scrubSec = scrubSec, trick = trick, next = next,
                    hasTracks = (version?.audioTracks?.size ?: 0) > 1 || started?.plan?.subtitle?.inventory?.isNotEmpty() == true || subsOnline || graph.demo,
                    chapters = chapters,
                    playFocus = playFocus, scrubFocus = scrubFocus,
                    onPlayPause = ::togglePause,
                    onJump = { d -> seekSource(srcPos() + d); touch() },
                    onScrub = { s -> scrubSec = s?.coerceIn(0.0, dur); touch() },
                    onCommitScrub = { scrubSec?.let { seekSource(it) }; scrubSec = null },
                    onPanel = { panel = it; touch() },
                    onNext = { playNext(false) },
                    onBack = { nav.back() },
                )
            }

            modeNote?.let { note ->
                Box(Modifier.align(Alignment.TopEnd).padding(top = G.safeTop, end = G.safeX).background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    T("Display $note", Type.meta, color = G.ink)
                }
            }

            if (skip != null && panel == Panel.None && !postPlay) {
                Box(Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = if (controls) 150.dp else G.safeBottom + 24.dp)) {
                    PillButton(skip.first, onClick = { skipped[skip.first] = true; seekSource(skip.second.end); touch() }, focusRequester = skipFocus)
                }
            }

            if (postPlay) PostPlay(next!!, seconds = settings.nextCountdown.takeIf { profile?.autoPlayNext != false } ?: 0, focus = nextFocus,
                onPlay = { playNext(false) },
                onAuto = { playNext(true) },
                onCredits = { postPlayDismissed = true; touch(); runCatching { rootFocus.requestFocus() } })

            when (panel) {
                Panel.Audio -> AudioSubtitlePanel(
                    started, subtitle, demoSubs = graph.demo, online = subsOnline && (version ?: w.versions.firstOrNull()) != null,
                    onFind = { panel = Panel.FindSubs },
                    onAudio = { idx -> panel = Panel.None; req = req.copy(startAt = srcPos(), audioTrackIndex = idx) },
                    onSubtitle = { t ->
                        panel = Panel.None
                        subtitle = t
                        if (!e.showSubtitle(t)) req = req.copy(startAt = srcPos(), subtitleTrackIndex = t?.combinedIndex ?: -1)
                    },
                )
                Panel.Speed -> SpeedPanel(e.speed) { e.changeSpeed(it); panel = Panel.None; showControls() }
                Panel.Episodes -> EpisodesStrip(w) { id -> panel = Panel.None; touch(); req = PlayRequest(id) }
                Panel.Chapters -> ChaptersStrip(chapters, pos, w) { c -> panel = Panel.None; seekSource(c.start + 0.5); showControls() }
                Panel.FindSubs -> FindSubtitlesPanel((version ?: w.versions.firstOrNull())?.fileId.orEmpty(), w) { lang ->
                    panel = Panel.None
                    wantSubLanguage = lang
                    if (graph.demo) { val t = SubtitleTrack("demo-$lang", 99, "srt", lang, null); subtitle = t; e.showSubtitle(t) }
                    else req = req.copy(startAt = srcPos())
                }
                Panel.None -> Unit
            }
        }
    }
    LaunchedEffect(phase) { if (phase == Phase.Playing) { delay(16); playFocus.focusSoon() } }
    LaunchedEffect(postPlay) { if (postPlay) { controls = false; nextFocus.focusSoon() } }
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

fun clock(seconds: Double): String {
    val s = seconds.coerceAtLeast(0.0).toLong()
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

// ---------------------------------------------------------------- controls

@Composable
private fun Controls(
    w: Item, e: Engine, pos: Double, dur: Double, scrubSec: Double?, trick: Trickplay?, next: Item?, hasTracks: Boolean,
    chapters: List<app.ethan.silo.Chapter>,
    playFocus: FocusRequester, scrubFocus: FocusRequester,
    onPlayPause: () -> Unit, onJump: (Double) -> Unit, onScrub: (Double?) -> Unit, onCommitScrub: () -> Unit,
    onPanel: (Panel) -> Unit, onNext: () -> Unit, onBack: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(140.dp).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(230.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))))

        Row(Modifier.padding(start = G.safeX, top = G.safeTop + 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Focusable(onBack, Modifier.size(34.dp), shape = CircleShape, scale = 1.1f, ring = false) { f ->
                Box(Modifier.fillMaxSize().background(if (f) G.focus else Color.Transparent), contentAlignment = Alignment.Center) {
                    Icon(Icons.back, 20.dp, if (f) Color.Black else G.ink)
                }
            }
            Gap(w = 12.dp)
            Column {
                if (w.isEpisode) {
                    T(w.seriesTitle ?: "", Type.title, maxLines = 1)
                    T(listOfNotNull(w.episodeLabel, w.title).joinToString("  "), Type.meta, maxLines = 1)
                } else T(w.title, Type.title, maxLines = 1)
            }
        }

        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = G.safeX, end = G.safeX, bottom = G.safeBottom)) {
            Scrubber(pos, dur, scrubSec, trick, w, scrubFocus, onScrub, onCommitScrub, chapters)
            Gap(h = 14.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(null, if (e.playing) Icons.pause else Icons.play, onClick = onPlayPause, focusRequester = playFocus)
                PillButton(null, Icons.back10, onClick = { onJump(-10.0) })
                PillButton(null, Icons.fwd10, onClick = { onJump(10.0) })
                Spacer(Modifier.weight(1f))
                if (w.isEpisode) PillButton("Episodes", Icons.episodes, onClick = { onPanel(Panel.Episodes) })
                if (chapters.size > 1) PillButton("Chapters", Icons.grid, onClick = { onPanel(Panel.Chapters) })
                if (hasTracks) PillButton("Audio & Subtitles", Icons.subtitles, onClick = { onPanel(Panel.Audio) })
                PillButton(if (e.speed == 1f) "Speed" else "${fmtSpeed(e.speed)}×", Icons.speed, onClick = { onPanel(Panel.Speed) })
                if (next != null) PillButton("Next Episode", Icons.next, onClick = onNext)
            }
        }
    }
}

private fun fmtSpeed(s: Float) = if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()

/**
 * The timeline. Focused, left and right move a preview point ten seconds at a
 * time, faster when held; select or a short pause commits the seek.
 */
@Composable
private fun Scrubber(pos: Double, dur: Double, scrubSec: Double?, trick: Trickplay?, w: Item, focus: FocusRequester, onScrub: (Double?) -> Unit, onCommit: () -> Unit, chapters: List<app.ethan.silo.Chapter> = emptyList()) {
    var focused by remember { mutableStateOf(false) }
    var lastPress by remember { mutableLongStateOf(0L) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(scrubSec, lastPress) { if (scrubSec != null) { delay(1200); onCommit() } }
    val shown = scrubSec ?: pos
    val frac = if (dur > 0) (shown / dur).toFloat().coerceIn(0f, 1f) else 0f
    val playedFrac = if (dur > 0) (pos / dur).toFloat().coerceIn(0f, 1f) else 0f
    val thick by animateFloatAsState(if (focused) 6f else 4f, label = "scrub-thick")

    Column {
        BoxWithConstraints(Modifier.fillMaxWidth().height(if (scrubSec != null) 120.dp else 0.dp)) {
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
                            AKey.KEYCODE_DPAD_CENTER, AKey.KEYCODE_ENTER -> { if (scrubSec != null) onCommit(); true }
                            else -> false
                        }
                    }
                    .focusable(),
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                    val y = size.height / 2
                    val t = thick * density / 2
                    drawLine(Color(0x4DFFFFFF), Offset(0f, y), Offset(size.width, y), t)
                    drawLine(G.accent, Offset(0f, y), Offset(size.width * playedFrac, y), t)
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
            T(if (scrubSec != null) clock(scrubSec) else "-" + clock(dur - pos), Type.meta, color = G.ink, size = 14.sp)
        }
    }
}

/** One trickplay tile, cut out of its sheet. Falls back to the episode still. */
@Composable
private fun TrickThumb(trick: Trickplay?, positionMs: Long, w: Item, modifier: Modifier) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val sheets = remember(trick) { mutableStateMapOf<Int, ImageBitmap>() }
    val loc = trick?.locate(positionMs)
    LaunchedEffect(loc?.first?.index) {
        val sheet = loc?.first ?: return@LaunchedEffect
        if (sheets.containsKey(sheet.index)) return@LaunchedEffect
        val url = graph.catalog.imageUrl(sheet.url) ?: return@LaunchedEffect
        val r = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url).build())
        (r as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()?.let { sheets[sheet.index] = it }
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

@Composable
private fun LoadingCurtain(w: Item?) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (w != null) {
            Art(w.seriesBackdropUrl.takeIf { w.isEpisode } ?: w.backdropUrl, Modifier.fillMaxSize(), placeholder = Color.Black)
            Box(Modifier.fillMaxSize().background(Color(0xB3000000)))
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Spinner(48.dp)
            if (w != null) { Gap(h = 18.dp); T(if (w.isEpisode) "${w.episodeLabel ?: ""} ${w.title}".trim() else w.title, Type.title) }
        }
    }
}

@Composable
private fun FailedCurtain(w: Item?, message: String, onRetry: () -> Unit, onBack: () -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xF0000000)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(520.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            T("Can't play ${w?.title ?: "this title"}", Type.headline, align = androidx.compose.ui.text.style.TextAlign.Center)
            T(message, Type.body, align = androidx.compose.ui.text.style.TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Try again", onClick = onRetry, focusRequester = fr)
                PillButton("Back", onClick = onBack)
            }
        }
    }
    LaunchedEffect(message) { fr.focusSoon() }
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
private fun PostPlay(next: Item, seconds: Int, focus: FocusRequester, onPlay: () -> Unit, onAuto: () -> Unit, onCredits: () -> Unit) {
    val autoPlay = seconds > 0
    var left by remember(next.id) { mutableIntStateOf(seconds) }
    LaunchedEffect(next.id, autoPlay) {
        if (!autoPlay) return@LaunchedEffect
        while (left > 0) { delay(1000); left-- }
        onAuto()
    }
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.BottomEnd).padding(end = G.safeX, bottom = G.safeBottom + 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom,
        ) {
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
                        T(if (autoPlay) "Next episode in $left" else "Play next episode", Type.label, color = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioSubtitlePanel(
    started: StartedPlayback?, current: SubtitleTrack?, demoSubs: Boolean = false, online: Boolean = false, onFind: () -> Unit = {},
    onAudio: (Int) -> Unit, onSubtitle: (SubtitleTrack?) -> Unit,
) {
    val fr = remember { FocusRequester() }
    val audio = started?.version?.audioTracks.orEmpty()
    val activeAudio = started?.version?.effectiveAudioTrackIndex ?: audio.indexOfFirst { it.default }.coerceAtLeast(0)
    val subs = started?.plan?.subtitle?.inventory.orEmpty().ifEmpty {
        if (demoSubs) listOf(SubtitleTrack("demo-en", 1, "srt", "en", "English"), SubtitleTrack("demo-fr", 2, "srt", "fr", "French"), SubtitleTrack("demo-sdh", 3, "srt", "en", "English SDH", hearingImpaired = true)) else emptyList()
    }
    Box(Modifier.fillMaxSize().background(Color(0xD9000000))) {
        Row(Modifier.align(Alignment.Center).padding(horizontal = 80.dp), horizontalArrangement = Arrangement.spacedBy(60.dp)) {
            Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Audio", Type.title); Gap(h = 8.dp)
                if (audio.isEmpty()) T("Original", Type.meta)
                audio.forEachIndexed { i, a ->
                    val label = listOfNotNull(a.title ?: langName(a.language), a.layout ?: a.channels?.let { ch -> if (ch >= 6) "${ch - 1}.1" else if (ch == 2) "Stereo" else null }).joinToString(" · ")
                    OptionRow(label.ifBlank { "Track ${i + 1}" }, i == activeAudio, if (i == activeAudio) fr else null) { if (i != activeAudio) onAudio(i) }
                }
            }
            Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                T("Subtitles", Type.title); Gap(h = 8.dp)
                OptionRow("Off", current == null, if (audio.isEmpty() && current == null) fr else null) { onSubtitle(null) }
                subs.forEach { s ->
                    val label = listOfNotNull(s.label ?: langName(s.language), if (s.forced) "Forced" else null, if (s.hearingImpaired) "CC" else null).joinToString(" · ")
                    OptionRow(label.ifBlank { "Subtitle ${s.combinedIndex}" }, current?.trackId == s.trackId, if (audio.isEmpty() && current?.trackId == s.trackId) fr else null) { onSubtitle(s) }
                }
                if (online || demoSubs) { Gap(h = 8.dp); OptionRow("Find subtitles online", false, null, onFind) }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

private fun langName(code: String?): String? = code?.takeIf { it.isNotBlank() }?.let {
    java.util.Locale.forLanguageTag(it).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { it.uppercase() }
}

@Composable
fun OptionRow(label: String, selected: Boolean, fr: FocusRequester? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), RoundedCornerShape(6.dp), scale = 1f, ring = false, focusRequester = fr) { f ->
        Row(Modifier.fillMaxWidth().background(if (f) G.focus else Color.Transparent).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(22.dp)) { if (selected) Icon(Icons.check, 16.dp, if (f) Color.Black else G.ink) }
            T(label, Type.label, color = if (f) Color.Black else if (selected) G.ink else G.inkDim, maxLines = 1)
        }
    }
}

@Composable
private fun SpeedPanel(current: Float, onPick: (Float) -> Unit) {
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Color(0xD9000000)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            T("Playback speed", Type.title)
            Gap(h = 18.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f).forEach { s ->
                    PillButton(if (s == 1f) "1× (Normal)" else "${fmtSpeed(s)}×", active = abs(s - current) < 0.01f, onClick = { onPick(s) },
                        focusRequester = if (abs(s - current) < 0.01f) fr else null)
                }
            }
        }
    }
    LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
private fun EpisodesStrip(w: Item, onPick: (String) -> Unit) {
    val graph = LocalGraph.current
    var eps by remember { mutableStateOf<List<Item>?>(null) }
    LaunchedEffect(w.id) { eps = runCatching { graph.catalog.episodes(w.seriesId!!, w.seasonNumber!!) }.getOrDefault(emptyList()) }
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color(0x66000000), 1f to Color(0xF2000000)))) {
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom + 8.dp)) {
            T("Season ${w.seasonNumber ?: ""}", Type.title, Modifier.padding(start = G.safeX, bottom = 10.dp))
            val list = eps
            if (list == null) Box(Modifier.padding(start = G.safeX)) { Spinner(28.dp) } else {
                val current = list.indexOfFirst { it.id == w.id }.coerceAtLeast(0)
                val state = rememberLazyListState(current)
                LazyRow(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = G.safeX, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                    itemsIndexed(list, key = { _, it -> it.id }) { i, ep ->
                        Column(Modifier.width(200.dp)) {
                            Focusable({ if (ep.id != w.id) onPick(ep.id) }, Modifier.size(200.dp, 112.dp), focusRequester = if (i == current) fr else null) {
                                Art(ep.stillUrl ?: ep.backdropUrl, Modifier.fillMaxSize())
                                if (ep.id == w.id) Box(Modifier.align(Alignment.TopStart).padding(6.dp).background(G.accent, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                    T("Now playing", Type.caption, color = Color.White)
                                }
                                ep.progress?.let { app.ethan.tv.ui.components.ProgressLine(it, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp)) }
                            }
                            Gap(h = 6.dp)
                            T("${ep.episodeNumber ?: ""}. ${ep.title}", Type.label, maxLines = 1)
                            T(ep.overview.orEmpty(), Type.caption, maxLines = 2)
                        }
                    }
                }
                LaunchedEffect(Unit) { delay(16); fr.focusSoon() }
            }
        }
    }
}

/** Chapter thumbnails along the bottom. Select one to jump to it. */
@Composable
private fun ChaptersStrip(chapters: List<app.ethan.silo.Chapter>, pos: Double, w: Item, onPick: (app.ethan.silo.Chapter) -> Unit) {
    val graph = LocalGraph.current
    val fr = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color(0x66000000), 1f to Color(0xF2000000)))) {
        Column(Modifier.align(Alignment.BottomStart).padding(bottom = G.safeBottom + 8.dp)) {
            T("Chapters", Type.title, Modifier.padding(start = G.safeX, bottom = 10.dp))
            val current = chapters.indexOfLast { it.start <= pos }.coerceAtLeast(0)
            val state = rememberLazyListState(current)
            LazyRow(state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = G.safeX, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(G.cardGap + 4.dp)) {
                itemsIndexed(chapters, key = { _, c -> c.index }) { i, c ->
                    Column(Modifier.width(200.dp)) {
                        Focusable({ onPick(c) }, Modifier.size(200.dp, 112.dp), focusRequester = if (i == current) fr else null) {
                            Art(graph.catalog.imageUrl(c.thumbnailUrl) ?: w.stillUrl ?: w.backdropUrl, Modifier.fillMaxSize())
                            if (i == current) Box(Modifier.align(Alignment.TopStart).padding(6.dp).background(G.accent, RoundedCornerShape(3.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                T("Now", Type.caption, color = Color.White)
                            }
                        }
                        Gap(h = 6.dp)
                        T(c.title.ifBlank { "Chapter ${i + 1}" }, Type.label, maxLines = 1)
                        T(clock(c.start), Type.caption)
                    }
                }
            }
            LaunchedEffect(Unit) { delay(16); fr.focusSoon() }
        }
    }
}

/**
 * Subtitles from the server's providers, such as OpenSubtitles: pick a
 * language, then a release. Silo stores the file and playback picks it up.
 */
@Composable
private fun FindSubtitlesPanel(fileId: String, w: Item, onDone: (String) -> Unit) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val fr = remember { FocusRequester() }
    val device = java.util.Locale.getDefault().language.ifBlank { "en" }
    val languages = listOf(device, "en", w.originalLanguage).filterNotNull().map { it.take(2).lowercase() }.distinct()
    var lang by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<app.ethan.silo.SubtitleSearch?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lang) {
        val l = lang ?: return@LaunchedEffect
        results = null; error = null
        try { results = graph.catalog.searchSubtitles(fileId, listOf(l)) } catch (c: CancellationException) { throw c } catch (e: Exception) { error = friendly(e) }
    }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000))) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 120.dp).width(720.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            T("Find subtitles online", Type.title)
            Gap(h = 4.dp)
            T(if (lang == null) "Choose a language." else "Choose a release. The closest match to your file is first.", Type.meta)
            Gap(h = 10.dp)
            if (lang == null) {
                languages.forEachIndexed { i, l -> OptionRow(langName(l) ?: l, false, if (i == 0) fr else null) { lang = l } }
                LaunchedEffect(Unit) { fr.focusSoon() }
            } else {
                val r = results
                when {
                    error != null -> T(error!!, Type.body)
                    r == null -> Spinner(28.dp)
                    r.results.isEmpty() -> T("No ${langName(lang) ?: lang} subtitles found for this file.", Type.body)
                    else -> {
                        r.results.sortedByDescending { it.score }.take(8).forEachIndexed { i, res ->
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
                        }
                        LaunchedEffect(r) { fr.focusSoon() }
                    }
                }
                r?.warnings?.firstOrNull()?.let { Gap(h = 8.dp); T(it, Type.caption) }
            }
        }
        if (busy) Box(Modifier.align(Alignment.Center)) { Spinner(40.dp) }
    }
}
