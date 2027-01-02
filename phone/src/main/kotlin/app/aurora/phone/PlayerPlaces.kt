@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import app.aurora.silo.Cues
import app.aurora.silo.Item
import app.aurora.silo.SubtitleTrack
import app.aurora.silo.lounge.Listen
import app.aurora.silo.lounge.Moment
import app.aurora.silo.lounge.Moments
import app.aurora.silo.lounge.QuoteLine
import app.aurora.silo.lounge.Quotes
import app.aurora.touch.LightsKeep
import app.aurora.touch.MomentShelf
import app.aurora.touch.Prefs
import app.aurora.touch.Roaming
import app.aurora.touch.SearchField
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What the player offers beyond its own bar: a moment to save, a line to find, the sound alone. Each is null or false
 * where its switch is off. [ticks] are the saved moments along the time bar, each from 0 to 1.
 */
class PlaceTools(
    val save: (() -> Unit)? = null,
    /** How many moments this title has. */
    val saved: Int = 0,
    val lines: Boolean = false,
    val listen: (() -> Unit)? = null,
    val ticks: List<Float> = emptyList(),
)

/** The lines these add behind More. */
internal fun placeTools(state: ChromeState, onPanel: (ChromePanel?) -> Unit): List<Tool> = buildList {
    val p = state.places ?: return@buildList
    p.save?.let { add(Tool(Moments.SAVE, Icons.bookmark, run = it)) }
    if (p.saved > 0) add(Tool("Moments", Icons.bookmark, "Moments of this title: ${p.saved}", "${p.saved}") { onPanel(ChromePanel.Moments) })
    if (p.lines) add(Tool(Quotes.TITLE, Icons.search) { onPanel(ChromePanel.Lines) })
    p.listen?.let { add(Tool(Listen.LABEL, Icons.sound, "Listen: the picture goes dark and the sound plays on", run = it)) }
}

/** What acts at once from behind More, as Next does. */
internal val PLACE_STRAIGHT = setOf(Moments.SAVE, Listen.LABEL)

/** A saved moment is a small mark over the time bar. */
@Composable
internal fun MomentTicks(ticks: List<Float>) {
    if (ticks.isEmpty()) return
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        ticks.forEach { t -> drawRect(Color.White, Offset(t.coerceIn(0f, 1f) * size.width - 1.dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) }
    }
}

/** The subtitles' lines, or why there are none. [lines] null: the film has no subtitles with words. */
class LinesGot(val lines: List<QuoteLine>?, val fault: String? = null)

/** What the sheets for moments and lines read and do. The activity fills it in; a test may fill in its own. */
class PlacesDesk(
    /** The moments of what plays, in the order they come. */
    val moments: List<Moment> = emptyList(),
    /** Where the film is, in seconds. */
    val nowS: () -> Double = { 0.0 },
    /** Jumps there, in seconds of the film, with the way back offered. */
    val goTo: (Double) -> Unit = {},
    val lines: suspend () -> LinesGot = { LinesGot(null) },
    val episode: Boolean = false,
    /** Pauses the film while a line is looked for, and lets it play on after. */
    val hold: (Boolean) -> Unit = {},
)

/** The moments of this title. A tap plays from five seconds before. */
@Composable
internal fun MomentsPanel(desk: PlacesDesk?, done: () -> Unit) {
    val d = desk ?: return
    Column(Modifier.rolls()) {
        T("A tap plays from five seconds before.", Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = G.muted)
        d.moments.forEach { m -> LeadRow(m.name, m.line, arrow = false) { d.goTo(Moments.startAt(m)); done() } }
    }
}

/**
 * Find a line: a few letters, the lines that hold them with their times, and a tap jumps two seconds before one.
 * What is still to come would give the film away: it waits behind one more line.
 */
@Composable
internal fun LinesPanel(desk: PlacesDesk?, onPanel: (ChromePanel?) -> Unit, done: () -> Unit) {
    val d = desk ?: return
    var got by remember { mutableStateOf<LinesGot?>(null) }
    var query by remember { mutableStateOf("") }
    var later by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { got = d.lines() }
    DisposableEffect(Unit) { d.hold(true); onDispose { d.hold(false) } }
    val g = got
    val all = g?.lines
    when {
        g == null -> T(Quotes.LOADING, Type.body, Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = G.inkDim)
        all == null -> Column(Modifier.rolls().padding(8.dp)) {
            T(g.fault ?: Quotes.NEEDS, Type.title, Modifier.semantics { heading() }, color = G.ink)
            Gap(h = 8.dp)
            if (g.fault == null) T(Quotes.NEEDS_MORE, Type.body, color = G.inkDim)
            Gap(h = 16.dp)
            PillButton("Sound and subtitles", Icons.subtitles, onClick = { PanelFrom.sound = false; onPanel(ChromePanel.Tracks) })
        }
        else -> Column {
            SearchField(query, Quotes.HINT, Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) { query = it.take(60); later = false }
            val now = remember(query) { d.nowS() }
            val found = remember(query, all) { Quotes.search(all, query, now) }
            val jump = { l: QuoteLine -> d.goTo(Quotes.jumpTo(l)); done() }
            LazyColumn {
                item { T(if (query.isBlank()) "Said last" else if (found.before.isEmpty() && found.later.isEmpty()) Quotes.NOTHING else "Said so far", Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = G.muted) }
                items(found.before) { l -> LeadRow(l.text, Moments.clock(l.at), arrow = false) { jump(l) } }
                if (found.later.isNotEmpty()) {
                    if (!later) item { LeadRow(Quotes.laterLabel(found.later.size, d.episode), "They may give away what happens.") { later = true } }
                    else {
                        item { T(Quotes.laterLabel(found.later.size, d.episode), Type.caption, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), color = G.muted) }
                        items(found.later) { l -> LeadRow(l.text, Moments.clock(l.at), arrow = false) { jump(l) } }
                    }
                }
            }
        }
    }
}

private val DIM = Color(0xFFB9B6B0)
private val DIMMER = Color(0xFF8A8782)

/**
 * Listen mode: the picture is gone, the page is dark, and three large buttons are all there is to find without looking.
 * The sound plays on when the screen locks.
 */
@Composable
internal fun ListenLayer(state: ChromeState, now: () -> Long, onJump: (Int) -> Unit, onPlayPause: () -> Unit, onSleep: () -> Unit, onLeave: () -> Unit) {
    // The bar's clock stands still while the bar is hidden: this page reads the player itself, twice a second.
    var at by remember { mutableLongStateOf(state.positionMs) }
    LaunchedEffect(Unit) { while (true) { at = now(); kotlinx.coroutines.delay(500) } }
    val sleep = state.sleep
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { } }.safeDrawingPadding(), contentAlignment = Alignment.Center) {
        // A phone on its side is low: the two small buttons share a line, and everything stands closer.
        val low = maxHeight < 480.dp
        Column(Modifier.padding(horizontal = 24.dp, vertical = if (low) 8.dp else 24.dp).widthIn(max = if (low) 720.dp else 480.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            T(state.title, Type.lead, Modifier.semantics { heading() }, color = DIM, align = TextAlign.Center, maxLines = if (low) 1 else 2)
            state.detail?.let { T(it, Type.meta, Modifier.padding(top = 4.dp), color = DIMMER, align = TextAlign.Center, maxLines = if (low) 1 else 2) }
            T(Listen.place(at / 1000.0, state.durationMs / 1000.0), Type.label, Modifier.padding(top = if (low) 4.dp else 8.dp), color = DIMMER, maxLines = 1)
            Gap(h = if (low) 12.dp else 32.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (low) 48.dp else 24.dp)) {
                JumpButton(Listen.JUMP_S, forward = false, 80.dp, 48.dp) { onJump(-Listen.JUMP_S) }
                RoundButton(if (state.playing) Icons.pause else Icons.play, if (state.playing) "Pause" else "Play", if (low) 96.dp else 120.dp, tint = DIM, onClick = onPlayPause)
                JumpButton(Listen.JUMP_S, forward = true, 80.dp, 48.dp) { onJump(Listen.JUMP_S) }
            }
            Gap(h = if (low) 12.dp else 32.dp)
            val timer = sleep?.let { "Sleep timer: $it" } ?: "Sleep timer"
            if (low) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { PillButton(timer, Icons.moon, onClick = onSleep); PillButton(Listen.LEAVE, onClick = onLeave) }
            else { PillButton(timer, Icons.moon, onClick = onSleep); Gap(h = 12.dp); PillButton(Listen.LEAVE, onClick = onLeave) }
            Gap(h = if (low) 8.dp else 16.dp)
            T(Listen.ON, Type.caption, color = DIMMER, align = TextAlign.Center)
        }
    }
}

/** What the activity lends: the player, what plays, and the few things only it can do. */
internal class ExtrasHost(
    val player: () -> Player,
    val item: () -> Item?,
    val incognito: () -> Boolean,
    /** How far into the film this stream begins, in milliseconds. */
    val offsetMs: () -> Long,
    /** Seeks the player, with the way back offered as after a slip on the bar. */
    val seekTo: (Long) -> Unit,
    val say: (String) -> Unit,
    /** The subtitle files beside the stream, and the one on screen. */
    val side: () -> List<SubtitleTrack>,
    val shown: () -> SubtitleTrack?,
    /** The subtitle files of a title kept on this device. */
    val kept: () -> List<String>,
    val over: () -> Boolean,
    val inCredits: () -> Boolean,
    val hasNext: () -> Boolean,
    val sleepAtEnd: () -> Boolean,
    val asksStill: () -> Boolean,
    /** The film stands still and waits for somebody: the sleep timer ran out, a question is asked, the stream broke. */
    val waits: () -> Boolean,
    /** What leaving the app does to the film: it pauses and gives its stream back. */
    val park: () -> Unit,
    val session: () -> MediaSession?,
    val panel: (ChromePanel?) -> Unit,
    /** Whether the screen stays awake for the film. */
    val keepOn: (Boolean) -> Unit,
    /** The small window is offered anew, or no longer. */
    val small: () -> Unit,
)

/**
 * The player's part in moments, Find a line, House lights and listen mode. The activity calls [tick] twice a second
 * and asks [playsOn] when it goes out of sight; everything else starts from a button.
 */
internal class PlayerExtras(private val activity: ComponentActivity, private val graph: PhoneGraph, private val h: ExtrasHost) : ListenHost {
    var listening by mutableStateOf(false); private set
    private val lamps = app.aurora.touch.LampWatch(graph)
    private var hidden = false
    private var quietSince: Long? = null
    private var held = false
    private var linesOf: String? = null
    private var lines: LinesGot? = null
    private var pictureOf: String? = null
    override var art: android.graphics.Bitmap? = null; private set

    private val shelf get() = MomentShelf.of(graph)
    private fun filmS(): Double = (h.player().currentPosition + h.offsetMs()) / 1000.0
    private fun goTo(seconds: Double) = h.seekTo(((seconds * 1000).toLong() - h.offsetMs()).coerceAtLeast(0))
    private fun wantsPlay(p: Player) = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE

    /** The buttons behind More, as the switches in Settings leave them. Simple mode has none of them. */
    fun tools(durationMs: Long): PlaceTools? {
        val item = h.item() ?: return null
        if (Prefs.simple) return null
        val s = shelf
        return PlaceTools(
            save = if (s.on) ::save else null,
            saved = if (s.on) Moments.ofItem(s.all, item.id).size else 0,
            lines = s.lines,
            listen = if (s.listen && !listening) ::listen else null,
            ticks = if (s.on && durationMs > 0) Moments.ticks(s.all, item.id, durationMs / 1000.0) else emptyList(),
        )
    }

    private fun save() {
        val item = h.item() ?: return
        val (m, was) = shelf.save(item, filmS())
        h.say(Moments.saved(m, was))
    }

    fun desk(): PlacesDesk {
        val item = h.item()
        return PlacesDesk(
            moments = if (item == null) emptyList() else Moments.ofItem(shelf.all, item.id),
            nowS = ::filmS, goTo = ::goTo, lines = ::readLines, episode = item?.isEpisode == true, hold = ::hold,
        )
    }

    private fun hold(on: Boolean) {
        val p = h.player()
        if (on) { held = p.playWhenReady; if (held) p.pause() } else if (held) { held = false; p.play() }
    }

    /** The words of the subtitles: those on screen if they are text, else the profile's language, else the first with words. Read once a title. */
    private suspend fun readLines(): LinesGot {
        val id = h.item()?.id
        lines?.takeIf { linesOf == id && it.lines != null }?.let { return it }
        val kept = h.kept()
        val track = Quotes.pick(h.side(), h.shown(), listOf(Roaming.subtitleLanguage))
        val got = withContext(Dispatchers.IO) {
            runCatching {
                val texts = if (kept.isNotEmpty()) kept.asSequence().map { java.io.File(it) }.filter { it.length() in 1..MAX_BYTES }.map { it.readText() }
                else track?.url?.let { u ->
                    graph.http.newCall(okhttp3.Request.Builder().url(graph.silo.streamUrl(u)).build()).execute().use { r ->
                        if (!r.isSuccessful) throw java.io.IOException("subtitles ${r.code}")
                        sequenceOf(r.peekBody(MAX_BYTES).string())
                    }
                } ?: emptySequence()
                LinesGot(texts.map { Quotes.lines(Cues.read(it)) }.firstOrNull { it.isNotEmpty() })
            }.getOrElse { LinesGot(null, Quotes.FAILED) }
        }
        lines = got; linesOf = id
        return got
    }

    /** Twice a second, from the player's own watch. Nothing here waits for a lamp or a server. */
    fun tick() {
        val p = h.player()
        tellLamps(p)
        if (listening) keepListening(p)
    }

    private fun tellLamps(p: Player) {
        // A series which plays on keeps its lamps down through the credits: they come up when nothing follows.
        lamps.tick(h.item(), p.isPlaying, wantsPlay(p) && !h.over(), h.inCredits() && !h.hasNext(), h.incognito())
    }

    /** The player closes: the lamps return, and nothing goes on out of sight. */
    fun close() {
        lampsBack()
        if (listening) leaveListen()
    }

    // ------------------------------------------------------------------ listen mode

    private fun listen() {
        listening = true; hidden = false; quietSince = null
        h.panel(null); h.keepOn(false); h.small()
        ListenButtons.show(h.session(), true)
        loadArt()
        ListenService.start(activity, this)
        h.say(Listen.ON)
    }

    /** Back to the picture. The film goes on as it was. */
    fun leaveListen() {
        if (!listening) return
        listening = false; quietSince = null
        ListenButtons.show(h.session(), false)
        ListenService.stop(activity)
        h.keepOn(true); h.small()
    }

    /** The app goes out of sight. True: the sound plays on, and the activity keeps its stream. False: the film stops there, and the lamps return. */
    fun staysOn(): Boolean {
        val on = Listen.away(listening, wantsPlay(h.player()), h.over()) == Listen.Away.PlaysOn
        // Paused and put away: listen mode ends, and the stream goes back as it always does.
        if (!on) { if (listening) leaveListen(); lampsBack() }
        hidden = on; quietSince = null
        return on
    }

    private fun lampsBack() = lamps.stop(h.item(), h.incognito())

    /** Back in sight. */
    fun seen() { hidden = false; quietSince = null }

    private fun keepListening(p: Player) {
        ListenService.refresh(activity, this)
        if (!hidden) return
        // Nobody is there to answer: the stream goes back now, and the page waits for whoever returns.
        if (h.waits()) { endAway(); return }
        val now = android.os.SystemClock.elapsedRealtime()
        if (p.playbackState == Player.STATE_ENDED || h.over()) {
            // Nobody is there to press Next or to answer "Still watching?".
            if (Listen.atEnd(true, true, h.hasNext(), Roaming.autoNext, h.sleepAtEnd(), h.asksStill()) != Listen.End.Next) { endAway(); return }
        }
        if (wantsPlay(p) && !h.over()) { quietSince = null; return }
        val since = quietSince ?: now.also { quietSince = it }
        if (!Listen.holds(true, now - since)) endAway()
    }

    /** Out of sight and done: the stream goes back to the server, and the notification goes. */
    private fun endAway() {
        val away = hidden
        leaveListen()
        hidden = false
        if (away) { lampsBack(); h.park() }
    }

    private fun loadArt() {
        val item = h.item() ?: return
        val url = graph.catalog.imageUrl(item.seriesPosterUrl?.takeIf { item.isEpisode } ?: item.posterUrl ?: item.backdropUrl) ?: return
        if (url == pictureOf) return
        pictureOf = url; art = null
        ListenService.picture(activity, url) { b -> if (pictureOf == url) { art = b; if (listening) ListenService.refresh(activity, this, force = true) } }
    }

    // ---- what the notification and the lock screen ask for

    override val title: String get() = h.item()?.let { it.seriesTitle?.takeIf { _ -> it.isEpisode } ?: it.title }.orEmpty()
    override val line: String? get() = h.item()?.takeIf { it.isEpisode }?.let { listOfNotNull(it.episodeLabel, it.title.takeIf { t -> t.isNotBlank() }).joinToString("  ·  ") }
    override val playing: Boolean get() = wantsPlay(h.player())
    override val token: android.media.session.MediaSession.Token? get() = h.session()?.platformToken

    override fun jump(seconds: Int) {
        val p = h.player()
        val to = (p.currentPosition + seconds * 1000L).coerceAtLeast(0).let { t -> p.duration.takeIf { it > 0 }?.let { d -> t.coerceAtMost(d) } ?: t }
        p.seekTo(to)
    }

    override fun playPause() {
        val p = h.player()
        if (wantsPlay(p)) p.pause() else { if (p.playbackState == Player.STATE_ENDED) p.seekTo(0); p.play() }
    }

    /** The notification was swiped away, or its Stop was pressed: the sound stops and listen mode ends. */
    override fun dismissed() {
        h.player().pause()
        if (Listen.dismissed() == Listen.Away.Parks) endAway()
    }

    private companion object { const val MAX_BYTES = 16L * 1024 * 1024 }
}

/** The lamps, asked over a client of their own: nothing of Silo's sign-in goes to them, and none waits longer than a film can spare. */
internal object PhoneLights {
    /** Set by tests, in place of the network. */
    @androidx.annotation.VisibleForTesting var transport: app.aurora.silo.SiloTransport? = null

    fun make(graph: PhoneGraph): app.aurora.silo.lights.HouseLights {
        val plain = transport ?: app.aurora.silo.OkHttpTransport(okhttp3.OkHttpClient.Builder().connectTimeout(2, java.util.concurrent.TimeUnit.SECONDS).callTimeout(6, java.util.concurrent.TimeUnit.SECONDS).retryOnConnectionFailure(false).followRedirects(false).build())
        return app.aurora.silo.lights.HouseLights(plain, graph.scope, { LightsKeep.setup(graph) }, { LightsKeep.minutesNow() })
    }
}
