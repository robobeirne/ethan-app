package app.aurora.tv.ui.components

import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.draw.drawWithCache
import app.aurora.tv.Brand
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import kotlinx.coroutines.launch
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.SiloException
import app.aurora.silo.TEMPORARY_PASSWORD
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.Motion
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.CancellationException

/** The three states every remote read passes through. */
sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val error: Throwable) : Load<Nothing>
}

val <T> Load<T>.value: T? get() = (this as? Load.Ready<T>)?.value

class Loader<T>(val state: MutableState<Load<T>>, private val retryTick: MutableState<Int>) {
    /** The last refresh failed and what shows is from before it: the reason. Null once the server answers again. */
    var stale by mutableStateOf<Throwable?>(null)
    /** When what shows was read, in milliseconds. 0 for a copy kept from another day. */
    var readAt by androidx.compose.runtime.mutableLongStateOf(0L)
    val load: Load<T> get() = state.value
    fun retry() { retryTick.value++ }
    fun set(v: T) { state.value = Load.Ready(v) }
}

/**
 * Where loaders run their work: network replies are parsed, libraries ranked and rows
 * built away from the UI thread. Tests set it to the main dispatcher for determinism.
 */
@Volatile var loaderDispatcher: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.Default

/**
 * Runs [block] when [key] changes or on [Loader.retry]. A cached [initial]
 * value shows at once and the fresh read replaces it without a spinner.
 */
@Composable
fun <T> rememberLoader(key: Any?, initial: T? = null, block: suspend () -> T): Loader<T> {
    val state = remember(key) { mutableStateOf<Load<T>>(if (initial != null) Load.Ready(initial) else Load.Loading) }
    val tick = remember(key) { mutableIntStateOf(0) }
    val loader = remember(key) { Loader(state, tick) }
    LaunchedEffect(key, tick.intValue) {
        if (tick.intValue > 0 && state.value !is Load.Ready) state.value = Load.Loading
        state.value = try {
            Load.Ready(kotlinx.coroutines.withContext(loaderDispatcher) { block() }.also { app.aurora.tv.ui.nav.Lift.still() }).also { loader.stale = null; loader.readAt = System.currentTimeMillis() }
        } catch (c: CancellationException) { throw c } catch (t: Throwable) {
            if (state.value is Load.Ready) { loader.stale = t; state.value } else Load.Failed(t)
        }
    }
    return loader
}

/**
 * My List changes made in this sitting, by title. A page loaded before the change still
 * says the old answer, and a reload does not always bring the new one: a button which
 * shows the list state asks here first.
 */
object Listed {
    val now = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    fun of(id: String, loaded: Boolean?): Boolean = now[id] ?: (loaded == true)
}

/** The last thing the remote focused, so a closing panel can hand focus back to what opened it. */
object FocusTrail {
    var last: FocusRequester? = null
    /** What held focus before [last]. */
    var before: FocusRequester? = null
    /** The newest thing focused which is none of [not]: the card a side menu was opened from, while focus sits in the menu. */
    fun lastOutside(not: Collection<FocusRequester>): FocusRequester? = listOf(last, before).firstOrNull { it != null && it !in not }
    /** Panels open now. Page-level Back handlers stand aside while one is, so Back closes the panel first. */
    var panels by androidx.compose.runtime.mutableIntStateOf(0)
    /** The card whose action panel is open, so a question an action asks can hand focus back to it. */
    var origin: FocusRequester? = null
    /** Where a panel that has just closed is sending focus, until focus lands there. */
    var returning: FocusRequester? = null
    /** What opened each panel on screen now, oldest first. */
    val openers = ArrayList<FocusRequester>()
    /** Where focus goes when [returning] has left the screen. */
    var fallback: FocusRequester? = null
    /** Where a question an action asked wants focus once it has closed, after any panel has been paid. */
    var lastWord: FocusRequester? = null
    /** Bumped each time a panel closes and owes its opener focus: the page's root then pays. */
    var owed by androidx.compose.runtime.mutableIntStateOf(0)
    /** Page roots on screen now. With none, a closing panel hands focus back itself. */
    var roots = 0

    /** Focus back to what opened the panel that has just closed, or to that panel's own opener. */
    suspend fun handBack(o: FocusRequester, fallback: FocusRequester?) {
        if (!o.focusSoon() && fallback != null && fallback !== o) { returning = fallback; fallback.focusSoon() }
        if (returning === o || returning === fallback) returning = null
    }
}

/**
 * Pays focus back for panels that have closed. It sits at the root of the app, so its clock is
 * the clock the screen is drawn by, and it is still there after the panel and the panel's own
 * scope have gone.
 */
@Composable
fun FocusHandBack() {
    DisposableEffect(Unit) { FocusTrail.roots++; onDispose { FocusTrail.roots-- } }
    LaunchedEffect(FocusTrail.owed) {
        val last = FocusTrail.lastWord
        FocusTrail.returning?.let { FocusTrail.handBack(it, FocusTrail.fallback) }
        // A question an action asked has the last word on where focus sits.
        if (last != null) { if (FocusTrail.lastWord === last) FocusTrail.lastWord = null; last.focusSoon() }
    }
}

/**
 * For a line of buttons: Right from the last one stays put. Without this the D-pad
 * hunts for the nearest thing to the right, which is often a line above or below.
 */
fun Modifier.endsRight(): Modifier = this.focusProperties {
    onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Right) cancelFocusChange() }
}.focusGroup()

/** A row of cards that scrolls sideways. Right on its last card stays there, on every page: see [endsRight]. */
@Composable
fun CardRow(
    modifier: Modifier = Modifier,
    state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    contentPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    horizontalArrangement: androidx.compose.foundation.layout.Arrangement.Horizontal = androidx.compose.foundation.layout.Arrangement.Start,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) = androidx.compose.foundation.lazy.LazyRow(Modifier.endsRight().then(modifier), state, contentPadding, horizontalArrangement = horizontalArrangement, content = content)

/**
 * For a panel over a page: the D-pad can't wander onto the page behind it,
 * and when the panel goes, focus returns to the card, chip or row that opened it.
 */
@Composable
fun Modifier.modal(): Modifier {
    // A panel that opens while another is still handing focus back takes that panel's opener:
    // More, then Report a problem, then Back lands on More, however slow the frames are.
    val opener = remember { FocusTrail.returning ?: FocusTrail.last }
    // Opened from a row of a panel that then goes away: that panel's own opener is the next best place.
    val fallback = remember { FocusTrail.openers.lastOrNull() }
    DisposableEffect(Unit) {
        FocusTrail.panels++
        opener?.let { FocusTrail.openers.add(it) }
        onDispose {
            FocusTrail.panels--
            opener?.let { o ->
                FocusTrail.openers.remove(o)
                FocusTrail.returning = o
                FocusTrail.fallback = fallback
                // The app's root pays the focus back. A panel shown with no root around it pays for itself.
                if (FocusTrail.roots > 0) FocusTrail.owed++
                else kotlinx.coroutines.CoroutineScope(androidx.compose.ui.platform.AndroidUiDispatcher.Main).launch { FocusTrail.handBack(o, fallback) }
            }
        }
    }
    return this.focusProperties { onExit = { cancelFocusChange() } }.focusGroup()
}

/**
 * Moves focus here once the node is attached, retrying for a few frames: a
 * screen's first request can land before layout or before key mode is on.
 */
suspend fun FocusRequester.focusSoon(): Boolean {
    var ok = false
    repeat(4) {
        androidx.compose.runtime.withFrameNanos { }
        // Throws when the thing it names has left the screen.
        val r = runCatching<Any?> { requestFocus() }
        ok = r.isSuccess && r.getOrNull() != false
        if (ok && it >= 1) return true
    }
    return ok
}

/** Words a person can act on, never a stack trace. */
fun friendly(t: Throwable): String = when {
    t is SiloException && t.isInsecure -> t.message
    t is SiloException && t.message == app.aurora.silo.discover.KidsCatalog.NOT_HERE -> "This one is not in Kids mode. Press Back and choose another."
    t is SiloException && t.needsNewPassword -> TEMPORARY_PASSWORD
    t is SiloException && t.isOffline -> "${Brand.NAME} can’t reach your Silo server. Check it is on and on the same network."
    t is SiloException && t.isAuth -> "Your sign-in has expired. Sign in again to continue."
    t is SiloException && t.status == 404 -> "This title is no longer on your server."
    t is SiloException && t.status >= 500 -> "Your Silo server had a problem. Try again in a moment."
    t is SiloException && t.status == 429 -> "Your Silo server is busy. Try again in a moment."
    // 422: the server does not take the question as this version asks it. Only an update mends that, so say so.
    t is SiloException && t.status == 422 -> "Your Silo server does not take this question the way ${Brand.NAME} asked it (422). Trying again will not help. Check for a newer ${Brand.NAME} in Settings."
    // Any other refusal: show Silo's own reason and code, so the cause is never hidden behind "can't reach".
    t is SiloException && t.status in 400..499 -> "Silo refused this request (${t.status}). ${t.message}".trim()
    // The server answered. What failed is reading the answer: say so, and say which answer, never "can't reach".
    t is SiloException && t.isUnreadable -> "Your Silo server answered, but ${Brand.NAME} could not read the answer (${t.message}). Update ${Brand.NAME} and your Silo server, then try again."
    t is SiloException && t.isCutShort -> "The connection dropped while your Silo server was answering (${t.message}). Try again."
    t is SiloException -> "Silo answered ${t.status}. ${t.message}".trim()
    t is java.net.SocketTimeoutException -> "Your Silo server took too long to answer."
    t is java.io.IOException -> "${Brand.NAME} can’t reach your Silo server. Check your network."
    else -> t.message?.takeIf { it.length < 160 } ?: "Something went wrong."
}

/** What helps after a failure, and how it is headed. */
internal enum class Mend(val head: String) {
    Again("Can’t load this"), Server("Can’t reach your server"), Back("This title is gone"), SignIn("You are signed out"), Update("The app needs an update")
}

internal fun mendOf(t: Throwable): Mend = when {
    t is SiloException && t.isInsecure -> Mend.Again
    t is SiloException && t.isOffline -> Mend.Server
    t is SiloException && t.isAuth && !t.needsNewPassword -> Mend.SignIn
    t is SiloException && t.status == 404 -> Mend.Back
    t is SiloException && (t.status == 422 || t.isUnreadable) -> Mend.Update
    t is SiloException -> Mend.Again
    t is java.net.SocketTimeoutException || t is java.io.IOException -> Mend.Server
    else -> Mend.Again
}

/**
 * [grab] false is for a part of a page which has its own first button: an error in
 * one section must not pull focus away from Play.
 */
@Composable
fun ErrorPanel(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier, retryFocus: FocusRequester? = null, grab: Boolean = true) {
    val graph = app.aurora.tv.LocalGraph.current
    // A child's page has none of the buttons below: they lead to the settings and to the sign-in.
    if (graph.kids && !graph.grownUp) { app.aurora.tv.ui.screens.KidsTrouble(error, onRetry, modifier, retryFocus, grab); return }
    val fr = retryFocus ?: remember { FocusRequester() }
    val nav = app.aurora.tv.ui.nav.LocalNav.current
    val server = graph.store.server
    val profile = graph.store.profile?.id
    // Simple mode keeps to its page: its own door stands on it.
    val mend = mendOf(error).let { if (it == Mend.Back && nav.stack.size < 2 || it == Mend.SignIn && server == null || graph.settings.simpleMode && (it == Mend.SignIn || it == Mend.Update)) Mend.Again else it }
    Column(modifier.widthIn(max = 460.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        T(mend.head, Type.headline, align = TextAlign.Center)
        T(friendly(error), Type.body, align = TextAlign.Center)
        // The button does what can help. Where a second try can too, it stands beside it.
        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            when (mend) {
                Mend.Again, Mend.Server -> PillButton("Try again", onClick = onRetry, focusRequester = fr)
                Mend.Back -> PillButton("Go back", onClick = { nav.back() }, focusRequester = fr)
                Mend.SignIn -> PillButton("Sign in", onClick = { nav.signInAgain(server!!, profile) }, focusRequester = fr)
                Mend.Update -> {
                    PillButton("Check for updates", onClick = { nav.go(app.aurora.tv.ui.nav.Route.SettingsPage("about")) }, focusRequester = fr)
                    PillButton("Try again", onClick = onRetry)
                }
            }
        }
    }
    if (grab) LaunchedEffect(Unit) { fr.focusSoon() }
}

@Composable
fun Spinner(size: Dp = 40.dp, color: Color = G.ink, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "spin")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "spin-angle")
    Canvas(modifier.size(size)) {
        val w = this.size.width * 0.09f
        rotate(a) {
            drawArc(color, 0f, 270f, false, Offset(w / 2, w / 2), Size(this.size.width - w, this.size.height - w), style = Stroke(w, cap = StrokeCap.Round))
        }
    }
}

@Composable
fun Centered(modifier: Modifier = Modifier.fillMaxSize(), content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) { content() }
}

/** A QR code drawn as modules on a white tile, so phones read it from across the room. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val matrix = remember(text) {
        runCatching {
            QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
        }.getOrNull()
    }
    Canvas(modifier.background(Color.White, RoundedCornerShape(G.rCard)).padding(8.dp)) {
        val m = matrix ?: return@Canvas
        val cell = minOf(size.width / m.width, size.height / m.height)
        val ox = (size.width - cell * m.width) / 2
        val oy = (size.height - cell * m.height) / 2
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (m[x, y]) drawRect(Color.Black, Offset(ox + x * cell, oy + y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

/**
 * The on-screen keyboard: a letter grid moved with the D-pad, as on every
 * big streaming app. [extended] adds the symbols server addresses and
 * passwords need.
 */
@Composable
fun Keyboard(
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    extended: Boolean = false,
    firstKey: FocusRequester? = null,
    columns: Int = 6,
    /** Shown as a Clear key, and on a long press of Delete. */
    onClear: (() -> Unit)? = null,
) {
    var shift by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }
    val letters = ('a'..'z').map { it.toString() } + ('1'..'9').map { it.toString() } + "0"
    val syms = listOf(".", ":", "/", "-", "_", "@", "!", "?", "#", "$", "%", "&", "*", "+", "=", "(", ")", "~", ",", ";", "'", "\"", "<", ">", "[", "]", "{", "}", "|", "\\", "^", "`")
    val keys = if (symbols) syms else letters
    val keyW = 40.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onClear != null) {
                KeyCap(null, Icons.space, keyW * 2 + 4.dp) { onKey(" ") }
                KeyCap(null, Icons.backspace, keyW * 2 + 4.dp, onLong = onClear) { onBackspace() }
                KeyCap("Clear", null, keyW * 2 + 4.dp) { onClear() }
            } else {
                KeyCap(null, Icons.space, keyW * 3 + 8.dp) { onKey(" ") }
                KeyCap(null, Icons.backspace, keyW * 3 + 8.dp) { onBackspace() }
            }
        }
        keys.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { k ->
                    val shown = if (shift && !symbols) k.uppercase() else k
                    // Focus starts on a letter, so the first OK types something you can see.
                    KeyCap(shown, null, keyW, if (k == keys.first()) firstKey else null) { onKey(shown) }
                }
            }
        }
        if (extended) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCap(if (shift) "abc" else "ABC", null, keyW * 2 + 4.dp) { shift = !shift; symbols = false }
            KeyCap(if (symbols) "abc" else "#+=", null, keyW * 2 + 4.dp) { symbols = !symbols }
            KeyCap(".", null, keyW) { onKey(".") }
            KeyCap(":", null, keyW) { onKey(":") }
        }
    }
}

@Composable
private fun KeyCap(label: String?, icon: ImageVector?, width: Dp, fr: FocusRequester? = null, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.width(width).height(36.dp), shape = RoundedCornerShape(G.rSmall), scale = 1f, ring = false, focusRequester = fr, onLongClick = onLong,
        label = label ?: if (icon == Icons.space) "Space" else "Delete") { f ->
        Box(Modifier.fillMaxSize().background(turning(if (f) G.focus else G.fill(0.12f)).value), contentAlignment = Alignment.Center) {
            val c = if (f) G.onFocus else G.ink
            if (label != null) T(label, Type.label, color = c, size = 16.sp, weight = FontWeight.SemiBold)
            if (icon != null) Icon(icon, 18.dp, c)
        }
    }
}

/** True while a screen reader such as VoiceView runs: what goes by itself then waits longer, or stays. */
fun readsAloud(context: android.content.Context): Boolean =
    context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

/** A short confirmation at the bottom of the screen, such as "Added to My List". It stands for as long as its words take to read. */
object Toast {
    var message by androidx.compose.runtime.mutableStateOf<String?>(null)
        private set
    private var serial by androidx.compose.runtime.mutableIntStateOf(0)
    /** True while the message waits for a key. */
    private var waits = false
    private var since = 0L
    /** For how long its caller asked it to stand, where that is a matter of more than its words. */
    private var asked: Long? = null

    /** Two seconds to look down and a third of a second a word, nine at most. A screen reader takes about twice as long, after what it was saying. */
    fun time(text: String, spoken: Boolean): Long {
        val words = text.split(' ', '\n').count { it.isNotBlank() }
        return if (spoken) (4000L + 600L * words).coerceAtMost(20_000L) else (2000L + 350L * words).coerceAtMost(9_000L)
    }

    /** Puts [text] up for as long as it takes to read, or for exactly [ms]. */
    fun show(text: String, ms: Long? = null) = put(text, false, ms)

    /** Something stopped the film: [text] stands until a key is pressed, because nobody may be looking when it comes. */
    fun stay(text: String) = put(text, true, null)

    private fun put(text: String, stays: Boolean, ms: Long?) {
        message = text; asked = ms; waits = stays; since = android.os.SystemClock.uptimeMillis(); serial++
    }

    /** A key was pressed. A message that waited for one goes, once it has stood as long as any other would. */
    fun key() {
        if (message != null && waits) { waits = false; serial++ }
    }

    /** Takes [text] down early, if it is still the one up. */
    fun hide(text: String) { if (message == text) message = null }

    @Composable
    fun Host() {
        val text = message
        val rise = androidx.compose.ui.platform.LocalDensity.current
        // What it said stays on it while it goes.
        val said = androidx.compose.runtime.remember { arrayOf("") }
        if (text != null) said[0] = text
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(serial) {
            val words = message ?: return@LaunchedEffect
            if (waits) return@LaunchedEffect
            val stood = android.os.SystemClock.uptimeMillis() - since
            kotlinx.coroutines.delay(((asked ?: time(words, readsAloud(context))) - stood).coerceAtLeast(0L))
            message = null
        }
        androidx.compose.animation.AnimatedVisibility(
            text != null,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(G.fast)) + androidx.compose.animation.slideInVertically(app.aurora.tv.ui.theme.Motion.soft()) { with(rise) { 24.dp.roundToPx() } },
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(G.fast)),
        ) {
            Box(Modifier.fillMaxSize().stepsBack(foot = true).padding(bottom = G.safeBottom + 12.dp), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier.widthIn(max = 720.dp).background(G.panel, RoundedCornerShape(G.rCard)).padding(horizontal = 24.dp, vertical = 8.dp)
                        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                ) { T(said[0], Type.label, align = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
}

/**
 * The page steps back under a message: its own ground comes up from the edge the message stands by, so no word of the page
 * reads against it. Along the whole [foot], or out of the top right corner.
 */
internal fun Modifier.stepsBack(foot: Boolean): Modifier = drawWithCache {
    val c = G.ground
    if (foot) {
        val h = 152.dp.toPx(); val from = size.height - h
        val brush = androidx.compose.ui.graphics.Brush.verticalGradient(0f to c.copy(alpha = 0f), 0.3f to c.copy(alpha = 0.5f), 0.55f to c.copy(alpha = 0.92f), 1f to c.copy(alpha = 0.96f), startY = from, endY = size.height)
        onDrawBehind { drawRect(brush, androidx.compose.ui.geometry.Offset(0f, from), androidx.compose.ui.geometry.Size(size.width, h)) }
    } else {
        val w = 640.dp.toPx(); val flat = 0.22f
        val brush = androidx.compose.ui.graphics.Brush.radialGradient(0f to c.copy(alpha = 0.96f), 0.62f to c.copy(alpha = 0.9f), 1f to c.copy(alpha = 0f), center = androidx.compose.ui.geometry.Offset(size.width, 0f), radius = w)
        onDrawBehind { scale(1f, flat, androidx.compose.ui.geometry.Offset(size.width, 0f)) { drawRect(brush, androidx.compose.ui.geometry.Offset(size.width - w, 0f), androidx.compose.ui.geometry.Size(w, w)) } }
    }
}

/**
 * How strong the first row of a list is with [gone] points of it above the edge and [left] still under it. A row at rest may have the
 * air over its heading gone, and several strips can be one row: while a whole strip of it is left, it is all there.
 */
internal fun stillHere(gone: Float, left: Float): Float = maxOf(1f - (gone - 28f) / 32f, (left - 60f) / 40f).coerceIn(0f, 1f)

/** How much of the first row on show has gone up past the list's edge, at most [most]. It grows with the distance and ends with the row, so what stands whole under it is never touched. */
internal fun androidx.compose.foundation.lazy.LazyListState.cutAbove(most: Float): Float {
    val at = layoutInfo.visibleItemsInfo.firstOrNull { it.offset + it.size > layoutInfo.viewportStartOffset } ?: return 0f
    val gone = layoutInfo.viewportStartOffset - at.offset
    return minOf(most, gone.toFloat(), (at.size - gone).toFloat()).coerceAtLeast(0f)
}

/**
 * Fades a scrolling list into the page at its top and bottom, so a part-scrolled row never looks cut.
 * At rest at its start there is nothing above to fade: [moved] says whether the list has left it.
 */
fun Modifier.fadeEdges(top: Dp = 28.dp, bottom: Dp = 28.dp, start: Dp = 0.dp, startAt: Dp = 0.dp, /** A list whose top fades by what of its first row has gone: see [cutAbove]. */ list: androidx.compose.foundation.lazy.LazyListState? = null, /** A list of whole rows: one that goes up fades as one while it still stands clear of the words above, and is never seen sliced. */ leaving: androidx.compose.foundation.lazy.LazyListState? = null, moved: () -> Boolean = { true }): Modifier = this
    // The list lets go of its own picture at the edges, so whatever stands behind (a sky, a film) passes through
    // whole. That takes a sheet of its own to draw on. A TV that fell behind on earlier pages draws without it.
    .graphicsLayer { compositingStrategy = if (app.aurora.tv.ui.nav.Lift.strained) androidx.compose.ui.graphics.CompositingStrategy.Auto else androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (app.aurora.tv.ui.nav.Lift.strained) return@drawWithContent
        val t = top.toPx().let { list?.cutAbove(it) ?: it }; val b = bottom.toPx(); val l = start.toPx(); val from = startAt.toPx()
        val mask = androidx.compose.ui.graphics.BlendMode.DstIn
        val none = Color.Transparent; val full = Color.Black
        val out = leaving?.layoutInfo?.let { i -> i.visibleItemsInfo.firstOrNull { it.offset + it.size > i.viewportStartOffset } }
        if (out != null) {
            val gone = (leaving.layoutInfo.viewportStartOffset - out.offset).toFloat()
            val a = stillHere(gone / density, (out.size - gone) / density)
            if (a < 1f) drawRect(full.copy(alpha = a), size = androidx.compose.ui.geometry.Size(size.width, out.size - gone), blendMode = mask)
        }
        if (size.height > t + b) {
            if (t > 0f && moved()) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to none, 0.5f to full.copy(alpha = 0.42f), 1f to full, endY = t), size = androidx.compose.ui.geometry.Size(size.width, t), blendMode = mask)
            if (b > 0f) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to full, 1f to none, startY = size.height - b, endY = size.height),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - b), size = androidx.compose.ui.geometry.Size(size.width, b), blendMode = mask)
        }
        if (l > 0f) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to none, 1f to full, startX = from, endX = from + l), size = androidx.compose.ui.geometry.Size(from + l, size.height), blendMode = mask)
    }


/** A row of chips that runs past the right edge ends in a soft fade, as a list does at its foot. At its end nothing fades. */
fun Modifier.fadesOn(state: androidx.compose.foundation.ScrollState, wide: Dp = 72.dp): Modifier = this
    .graphicsLayer { compositingStrategy = if (!state.canScrollForward || app.aurora.tv.ui.nav.Lift.strained) androidx.compose.ui.graphics.CompositingStrategy.Auto else androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        if (state.canScrollForward && !app.aurora.tv.ui.nav.Lift.strained) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - wide.toPx(), endX = size.width), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }

/**
 * Which tile of a page of rows had focus, kept with the page, so Back from the grid a tile opened
 * lands on that tile again. A tile's key is its row's key, a bar, then its own name in the row.
 */
class TileFocus(private val saved: androidx.compose.runtime.MutableState<String?>) {
    private val spots = HashMap<String, FocusRequester>()
    /** True while [restore] is still looking: focus that lands elsewhere in that moment is not the viewer's choice. */
    private var restoring = false
    val key: String? get() = saved.value
    fun spot(key: String): FocusRequester = spots.getOrPut(key) { FocusRequester() }
    fun focused(key: String) { if (!restoring) saved.value = key }

    /** Puts focus back on the tile left, once its row has drawn. [reach] scrolls the page to a row by its key. */
    suspend fun restore(reach: suspend (rowKey: String) -> Unit): Boolean {
        val k = saved.value ?: return false
        restoring = true
        try {
            repeat(40) {
                androidx.compose.runtime.withFrameNanos { }
                if (runCatching<Any?> { spots[k]?.requestFocus() }.getOrNull() == true) return true
                reach(k.substringBefore('|'))
                kotlinx.coroutines.delay(50)
            }
            return false
        } finally { restoring = false }
    }
}

val LocalTileFocus = androidx.compose.runtime.compositionLocalOf<TileFocus?> { null }

/** Marks [content] as one tile of the page's [TileFocus]. Outside such a page it changes nothing. */
@androidx.compose.runtime.Composable
fun TileSpot(key: String, content: @androidx.compose.runtime.Composable () -> Unit) {
    val memory = LocalTileFocus.current
    if (memory == null) content()
    else androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.focusRequester(memory.spot(key)).onFocusChanged { if (it.hasFocus) memory.focused(key) }) { content() }
}

fun sideIn(): androidx.compose.animation.EnterTransition = androidx.compose.animation.slideInHorizontally(Motion.soft()) { it / 8 } + androidx.compose.animation.fadeIn(Motion.soft())
fun sideOut(): androidx.compose.animation.ExitTransition = androidx.compose.animation.slideOutHorizontally(Motion.soft()) { it / 8 } + androidx.compose.animation.fadeOut(Motion.brisk())

/**
 * A picture with words over its left foot: a fifth larger than its place and held to the left edge, so what the
 * picture shows moves to the right, out from under the words.
 */
fun Modifier.asideFromWords(): Modifier = layout { m, c ->
    if (!c.hasBoundedWidth || !c.hasBoundedHeight) { val p = m.measure(c); return@layout layout(p.width, p.height) { p.place(0, 0) } }
    val w = (c.maxWidth * 1.2f).toInt(); val h = (c.maxHeight * 1.2f).toInt()
    val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
    layout(c.maxWidth, c.maxHeight) { p.place(0, -((h - c.maxHeight) * 0.4f).toInt()) }
}
