package app.aurora.tv.ui.player

import kotlinx.datetime.toKotlinLocalTime

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import app.aurora.tv.ui.components.focusSoon
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.aurora.silo.Catalog
import app.aurora.tv.ui.components.Toast
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import app.aurora.silo.Item
import app.aurora.silo.MarkerSegment
import app.aurora.silo.lounge.Channel
import app.aurora.silo.lounge.House
import app.aurora.silo.lounge.Intermission
import app.aurora.silo.lounge.ShowTimes
import app.aurora.silo.lounge.SleepTimer
import app.aurora.silo.lounge.SpeedBook
import app.aurora.silo.lounge.AutoSkip
import app.aurora.silo.lounge.LiveStats
import app.aurora.silo.lounge.PreviousKey
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.silo.lounge.SubtitleLanguages
import app.aurora.silo.lounge.StillWatching
import app.aurora.silo.lounge.Stinger
import app.aurora.silo.PlayRequest
import app.aurora.silo.StartedPlayback
import app.aurora.silo.SubtitleTrack
import app.aurora.tv.LocalGraph
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.ReportProblemPanel
import app.aurora.silo.QualityChange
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.abs

internal const val HIDE_AFTER_MS = 5_000L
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

internal enum class Panel { None, Audio, Speed, Episodes, Chapters, FindSubs, SubTiming, Report, More, Moments, Quotes }

internal sealed interface Phase {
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
    val paused = rememberSaveable { mutableStateOf(false) }
    val m = remember { app.aurora.tv.Pulse.playAsked(); PlayerModel(initial, graph, nav, context, scope, paused) }
    // The order counts: what starts first in a page is what stands first in it.
    PageEffects(m)
    OpeningEffects(m)
    ClockEffects(m)
    FilmEffects(m)
    KeyEffects(m)
    LightEffects(m)
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent(m::key)
            .focusRequester(m.rootFocus).focusable(),
    ) {
        m.engine?.Surface(Modifier.fillMaxSize())
        val titled = titleShown(m)
        LoadingLayer(m, titled)
        Curtains(m, titled)
        val e = m.engine
        val w = m.watch
        if (e != null && w != null && m.phase == Phase.Playing) {
            FilmBar(m, e, w)
            FilmNotes(m)
            FilmButtons(m)
            FilmCards(m, e, w)
            FilmSheets(m, e, w)
            m.breakLeft?.let { left -> IntermissionCurtain(w, left, onResume = m::endBreak, onMore = { m.breakLeft = left + 5 * 60_000L }) }
        }
        NameAndDim(m, titled)
    }
    FocusEffects(m)
}

/** The page itself: which part of a sheet is open, the channels, a jump which waits for its last press. */
@Composable
private fun PageEffects(m: PlayerModel) {
    with(m) {
        LaunchedEffect(Unit) { delay(app.aurora.tv.ui.theme.Motion.ms(NAME_STAY_MS).toLong()); onPage = false }
        LaunchedEffect(panel) { if (panel != Panel.Speed) sleepOnly = false }

        LaunchedEffect(channelId) { if (channelId != null && channels.isEmpty()) channels = runCatching { graph.lounge.channels() }.getOrDefault(emptyList()) }

        // Presses while the stream opens again add up, and the stream opens once more where they end.
        LaunchedEffect(seekingTo) {
            val t = seekingTo ?: return@LaunchedEffect
            if (t == req.startAt) return@LaunchedEffect
            delay(SeekQueue.SETTLE_MS)
            Trace.say("presses during the opening moved the jump to ${t.toInt()} s")
            req = req.copy(startAt = t)
        }
    }
}

/** From the ask for a stream to the curtain going up. */
@Composable
private fun OpeningEffects(m: PlayerModel) {
    with(m) {
        LaunchedEffect(req, reopen) { start() }
        // While the card counts down, the next episode opens beside this one. The start above has taken it before this gives it back.
        val due by remember { derivedStateOf { aheadDue } }
        LaunchedEffect(due, next?.id) { if (due) openAhead() else dropAhead() }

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
    }
}

/** What runs beside the film: its clock, its reports, and leaving and coming back. */
@Composable
private fun ClockEffects(m: PlayerModel) {
    with(m) {
        LaunchedEffect(engine) { engine?.let { watchOver(it) } }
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
            panel == Panel.Audio || panel == Panel.SubTiming || panel == Panel.Speed || panel == Panel.More || panel == Panel.Episodes || panel == Panel.Moments -> SHEET_SHARE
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
        DisposableEffect(Unit) { onDispose { letGo.complete(Unit); dropAhead(); finishSession() } }
        // Leaving the app ends the session cleanly; Fire TV may reclaim memory while away.
        // Leaving the app (Home, or the Fire OS screensaver after a long pause) ends the stream and frees the decoder,
        // but keeps this page. Coming back reopens the stream paused at the same second, as Netflix does.
        var stoppedAt by rememberSaveable { mutableStateOf<Double?>(null) }
        // When the app left, and whether the film was playing or still loading then.
        var stoppedWhen by rememberSaveable { mutableLongStateOf(0L) }
        var stoppedPlaying by rememberSaveable { mutableStateOf(false) }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            dropAhead()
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
    }
}

/** What the place in the film brings: tips, the next one, the break, skips, the end. */
@Composable
private fun FilmEffects(m: PlayerModel) {
    with(m) {
        val e = engine
        val w = watch
        LaunchedEffect(Unit) {
            if (graph.kids || settings.simpleMode || channelId != null) return@LaunchedEffect
            snapshotFlow { phase == Phase.Playing && engine?.playing == true && (engine?.positionMs ?: 0) > 0 && !quiet && !controls && panel == Panel.None && skip == null }.first { it }
            delay(1_500)
            tip = KeyTip.next(context, stops.any)
            tip?.let { delay(Toast.time(it.text, app.aurora.tv.ui.components.readsAloud(context))) }
            tip = null
        }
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
        LaunchedEffect(takesOk, controls, phase, panel) { if (takesOk && !controls && phase == Phase.Playing && panel == Panel.None) skipFocus.focusSoon() }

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
    }
}

/** What a press leaves behind, and Back. */
@Composable
private fun KeyEffects(m: PlayerModel) {
    with(m) {
        val e = engine
        val w = watch
        // Left alone, the strip goes and leaves the film.
        LaunchedEffect(panel, lastInput, engine?.playing) { if (panel == Panel.Chapters && engine?.playing == true) { delay(STRIP_HIDE_MS); closeStrip() } }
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
        LaunchedEffect(w?.id) {
            if (w != null && seriesCast.isEmpty() && !castShut) seriesCast = borrowedCast(graph.catalog, w)
        }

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
    }
}

/** The name over the curtain. A title keeps the lettering it was opened with: an answer that comes later may leave it out, or name another. */
@Composable
private fun titleShown(m: PlayerModel): Item? {
    val letters = remember(m.req.contentId) { arrayOfNulls<String>(1) }
    // Never the film before: one frame of its name was enough to hold its lettering for the whole of this one.
    return titledFor(m.req.contentId, m.watch, m.early, m.earlyFor, m.next) { knownNow(m.graph, m.nav, it, opened = it == m.initial.contentId) }?.let { t ->
        if (letters[0].isNullOrBlank()) letters[0] = t.logoUrl
        if (t.logoUrl == letters[0]) t else t.copy(logoUrl = letters[0])
    }
}

/** One curtain from the press to the first picture: it is never taken down for a black screen in between, and it fades to the film. */
@Composable
private fun LoadingLayer(m: PlayerModel, titled: Item?) {
    with(m) {
        val e = engine
        AnimatedVisibility(curtain, enter = androidx.compose.animation.EnterTransition.None, exit = fadeOut(tween(app.aurora.tv.ui.theme.Motion.ms(CURTAIN_MS)))) {
            LoadingCurtain(titled, stage = stage, leaving = !curtain, picture = if (req.contentId == initial.contentId) from.picture ?: pictureOf(titled) else pictureOf(titled), house = House.name(settings.cinemaName, profile?.name), channel = channel,
                joining = req.startAt?.takeIf { channelId != null && it >= 60 }, jumpTo = seekingTo,
                waitedMs = waited, opened = phase == Phase.Playing,
                onRetry = { Trace.say("the viewer asks again after $waited ms of waiting for a stream"); letGo.complete(Unit); letGo = kotlinx.coroutines.CompletableDeferred(); reopen++ }, onBack = { nav.back() },
                note = { if (e != null && !graph.demo) WaitNote(e, started?.plan?.deliveredKbps) })
        }
    }
}

/** What stands in the place of the film: a fault, a question, an end. */
@Composable
private fun Curtains(m: PlayerModel, titled: Item?) {
    with(m) {
        val e = engine
        val w = watch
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
    }
}

/** The wait, and the bar with its name and time line. */
@Composable
private fun BoxScope.FilmBar(m: PlayerModel, e: Engine, w: Item) {
    with(m) {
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
                    waits != null -> ({ waits?.requestFocus(); Unit })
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
    }
}

/** One line at the top of the film. */
@Composable
private fun BoxScope.FilmNotes(m: PlayerModel) {
    with(m) {
        // One line at the top at a time, the one that matters most now: below the header while it shows, so nothing is written over anything.
        Box(Modifier.align(Alignment.TopCenter).padding(top = if (controls || quiet) 104.dp else G.safeTop)) {
            val bareTip = tip?.takeIf { !controls && !quiet && panel == Panel.None && !postPlay && breakLeft == null }
            when {
                heldFrom != null -> FilmNote("${SpeedBook.label(SpeedBook.HOLD)} while you hold OK", icon = Icons.speed)
                stingerShown && stingerNote != null && panel == Panel.None && breakLeft == null -> FilmNote(stingerNote.orEmpty(), icon = Icons.reel)
                incognito && controls && panel == Panel.None -> FilmNote("Incognito: not saved to your history", icon = Icons.eyeOff)
                bareTip != null -> FilmNote(bareTip.text)
                modeNote != null -> FilmNote("Display $modeNote")
            }
        }
    }
}

/** The one button which stands over the film, low on the right. */
@Composable
private fun BoxScope.FilmButtons(m: PlayerModel) {
    with(m) {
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
    }
}

/** The channel, the paused page, the next one, the numbers in the corner. */
@Composable
private fun BoxScope.FilmCards(m: PlayerModel, e: Engine, w: Item) {
    with(m) {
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
    }
}

/** The sheet which is open. */
@Composable
private fun FilmSheets(m: PlayerModel, e: Engine, w: Item) {
    with(m) {
        when (panel) {
            Panel.Moments, Panel.Quotes -> PlaceSheets(m, w)
            Panel.More -> MoreSheet(moreCast, moreItems,
                // The place is kept with the page, so Back from a person or another title returns to this minute.
                onPerson = { p -> p.personId?.let { id -> nav.replace(app.aurora.tv.ui.nav.Route.Player(req.copy(startAt = srcPos()))); nav.go(app.aurora.tv.ui.nav.Route.Person(id, p.name)) } },
                onItem = { panel = Panel.None; req = PlayRequest(it.playTarget) }, here = w)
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
    }
}

/** One name over the curtain and the film, and the dark of the sleep timer over all of it. */
@Composable
private fun BoxScope.NameAndDim(m: PlayerModel, titled: Item?) {
    with(m) {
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
}

/** Where the focus goes when the page changes. */
@Composable
private fun FocusEffects(m: PlayerModel) {
    with(m) {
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
            app.aurora.tv.ui.screens.PauseScore(w)
            if (of > 0) app.aurora.tv.ui.screens.PauseBarcode(w, (at / of).toFloat())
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
