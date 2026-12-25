package app.aurora.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.SiloException
import app.aurora.tv.LocalGraph
import app.aurora.tv.Settings
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Keyboard
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.components.modal
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What guessing costs. Four wrong answers are free; the fifth closes the pad for a minute, and every
 * wrong answer after a pause closes it for five. A right one clears the count. The count is saved, so
 * leaving the page or the app does not shorten a pause.
 */
object PinTries {
    const val FREE = 5
    /** A sum is easier to guess than four digits: the third wrong answer closes its pad. */
    const val SUM_FREE = 3
    const val FIRST_MS = 60_000L
    const val NEXT_MS = 300_000L

    private fun read(saved: String): Pair<Int, Long> = saved.split(':').let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to (it.getOrNull(1)?.toLongOrNull() ?: 0L) }

    /** How long the pad stays closed, in milliseconds. A clock set back never closes it for longer than one pause. */
    fun left(saved: String, now: Long): Long = (read(saved).second - now).coerceIn(0L, NEXT_MS)

    /** The count after one more wrong answer at [now]. */
    fun wrong(saved: String, now: Long, free: Int = FREE): String {
        val n = read(saved).first + 1
        return "$n:" + when { n < free -> 0L; n == free -> now + FIRST_MS; else -> now + NEXT_MS }
    }

    /** "1 minute", "48 seconds". */
    fun words(ms: Long): String { val s = ((ms + 999) / 1000).toInt(); return if (s >= 60) (s + 59).div(60).let { if (it == 1) "1 minute" else "$it minutes" } else if (s == 1) "1 second" else "$s seconds" }
}

/** The clock the pause runs on. Tests set it. */
internal var pinClock: () -> Long = { System.currentTimeMillis() }

/** Counts down a pause saved in [saved], once a second. 0 when the pad is open. */
@Composable
internal fun pinPause(saved: String): Long {
    var left by remember(saved) { mutableLongStateOf(PinTries.left(saved, pinClock())) }
    LaunchedEffect(saved) { while (left > 0) { delay(1000); left = PinTries.left(saved, pinClock()) } }
    return left
}

/**
 * The pad every code is typed on: the question on top, [slots] marks that fill, and twelve keys the
 * size of a thumb. The last key is [done], with that word on it, or a cross that cancels. While [closed]
 * the keys rest and focus waits on [forgot], or on the key that leaves.
 */
@Composable
internal fun CodePad(
    title: String,
    wrong: Boolean,
    typed: String,
    slots: Int,
    onDigit: (String) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    foot: String,
    show: Boolean = false,
    done: String? = null,
    onDone: () -> Unit = {},
    closed: Boolean = false,
    forgot: Pair<String, () -> Unit>? = null,
) {
    val first = remember { FocusRequester() }
    val way = remember { FocusRequester() }
    BackHandler { onCancel() }
    Box(Modifier.fillMaxSize().background(G.ground), contentAlignment = Alignment.Center) {
        app.aurora.tv.ui.theme.SkyBox { }
        Column(Modifier.modal(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Two lines are kept for the question, so the keys never move when it changes.
            Box(Modifier.width(560.dp).height(72.dp), contentAlignment = Alignment.BottomCenter) {
                T(title, Type.headline.copy(textAlign = TextAlign.Center), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (wrong) G.alert else G.ink, maxLines = 2)
            }
            Gap(h = 24.dp)
            Row(Modifier.height(if (show) 40.dp else 16.dp).semantics { contentDescription = "${typed.length} digits entered" }, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(slots) { i ->
                    if (show) Box(Modifier.size(48.dp, 40.dp).background(G.fill(0.12f), RoundedCornerShape(G.rSmall)), contentAlignment = Alignment.Center) { T(typed.getOrNull(i)?.toString() ?: "", Type.title) }
                    else Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < typed.length) G.ink else G.fill(0.20f)))
                }
                if (typed.length > slots) T("+${typed.length - slots}", Type.label)
            }
            Gap(h = 24.dp)
            if (!closed) listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "last").chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val label = when (k) { "⌫" -> "Delete"; "last" -> done ?: "Cancel"; else -> k }
                        Focusable(
                            { when (k) { "⌫" -> onDelete(); "last" -> if (done != null) onDone() else onCancel(); else -> onDigit(k) } },
                            Modifier.size(88.dp, 48.dp).semantics { contentDescription = label },
                            RoundedCornerShape(G.rSmall), scale = 1f, ring = false, focusRequester = if (k == "1") first else null,
                        ) { f ->
                            Box(Modifier.fillMaxSize().background(app.aurora.tv.ui.components.turning(if (f) G.focus else G.fill(0.12f)).value), contentAlignment = Alignment.Center) {
                                val c = if (f) G.onFocus else G.ink
                                when {
                                    k == "⌫" -> Icon(Icons.backspace, 20.dp, c)
                                    k == "last" && done == null -> Icon(Icons.close, 18.dp, c)
                                    else -> T(label, if (k == "last") Type.label else Type.title, color = c)
                                }
                            }
                        }
                    }
                }
                Gap(h = 8.dp)
            }
            Gap(h = 8.dp)
            T(foot, Type.caption)
            if (forgot != null || closed) {
                Gap(h = 12.dp)
                if (forgot != null) PillButton(forgot.first, onClick = forgot.second, focusRequester = way)
                else PillButton("Go back", onClick = onCancel, focusRequester = way)
            }
        }
    }
    LaunchedEffect(closed) { if (closed) way.focusSoon() else first.focusSoon() }
}

/**
 * A four-digit PIN pad over the page. [onPin] gets each full PIN and answers with a line to show, or
 * null once it has dealt with the PIN itself. With [guard] wrong answers count, and a run of them
 * closes the pad for a while; [reset] then offers the way back in for whoever forgot the PIN.
 */
@Composable
fun SimplePinPad(title: String, onCancel: () -> Unit, guard: Settings? = null, reset: (() -> Unit)? = null, onPin: (String) -> String?) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val pause = if (guard == null) 0L else pinPause(guard.pinTries)
    val shut = pause > 0
    CodePad(
        if (shut) "Too many tries. Wait ${PinTries.words(pause)}." else message ?: title, wrong = shut || message != null, typed = pin, slots = SimpleLock.DIGITS,
        onDigit = { d ->
            if (pin.length < SimpleLock.DIGITS) {
                message = null; pin += d
                if (pin.length == SimpleLock.DIGITS) {
                    val said = onPin(pin); pin = ""; message = said
                    if (guard != null) guard.pinTries = if (said == null) "" else PinTries.wrong(guard.pinTries, pinClock())
                }
            }
        },
        onDelete = { pin = pin.dropLast(1); message = null }, onCancel = onCancel,
        foot = if (shut) "The pad opens again by itself." else "Four digits. Back cancels.", closed = shut,
        forgot = reset?.let { "Forgot the PIN?" to it },
    )
}

/**
 * The way back in without the PIN: whoever holds the account this TV is signed in with approves a code on their
 * phone, or gives its password, on the phone's keys or on these. A right answer calls [onOpen]. The demo has no
 * account, so it opens at once. [title] and [act] say what for, on the page and on its button.
 */
@Composable
internal fun ServerCheck(onCancel: () -> Unit, title: String = "Sign in to clear the PIN", act: String = "Clear the PIN", onOpen: () -> Unit) {
    val graph = LocalGraph.current
    var password by remember { mutableStateOf(graph.demo) }

    /**
     * Runs a sign-in. It hands out a new session and forgets who was watching: both are put back at once. Another
     * account opens nothing, and this TV stays signed in as it was. Answers what to say, or null once it has opened.
     */
    suspend fun prove(signIn: suspend () -> app.aurora.silo.TokenPair?): String? {
        val st = graph.store
        val who = st.profile; val token = st.profileToken; val account = st.account; val access = st.accessToken; val refresh = st.refreshToken; val server = st.server
        fun back() { st.accessToken = access; st.refreshToken = refresh; st.account = account; st.server = server }
        return try {
            val pair = signIn()
            if (pair == null) WAITING_YET
            else {
                // A server that does not say whose sign-in it was is asked for its profiles: whoever watches here is one of them.
                val same = pair.user?.let { account == null || it.id == account.id } ?: runCatching { graph.silo.profiles().any { it.id == who?.id } }.getOrDefault(false)
                if (same) { st.account = pair.user ?: account; null } else { back(); "That is another account. Use the one this TV is signed in with." }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { if (st.accessToken != access) back(); throw e } finally { if (st.profile != who) st.profile = who; if (st.profileToken != token) st.profileToken = token }
    }

    BackHandler { onCancel() }
    Box(Modifier.fillMaxSize().background(G.ground), contentAlignment = Alignment.Center) {
        app.aurora.tv.ui.theme.SkyBox { }
        Column(Modifier.modal().width(640.dp).semantics { paneTitle = act }) {
            T(title, Type.headline)
            Gap(h = 4.dp)
            if (password) PasswordCheck(::prove, act, onOpen, onCancel, onCode = if (graph.demo) null else ({ password = false }))
            else {
                T("On your phone, open the link or scan the code, then approve. Use the account this Fire TV is signed in with.", Type.body)
                Gap(h = 24.dp)
                CodeCheck(::prove, onOpen) { fr ->
                    PillButton("Use a password instead", onClick = { password = true }, focusRequester = fr)
                    PillButton("Go back", onClick = onCancel)
                }
            }
        }
    }
}

/** What [ServerCheck] hears while no sign-in has come yet. */
private const val WAITING_YET = "waiting"

@Composable
private fun CodeCheck(prove: suspend (suspend () -> app.aurora.silo.TokenPair?) -> String?, onOpen: () -> Unit, others: @Composable (FocusRequester) -> Unit) {
    val graph = LocalGraph.current
    val way = rememberCodeWay(graph.store.server.orEmpty(), poll = { ask -> var got: app.aurora.silo.DeviceLoginPoll? = null; val said = prove { ask().also { got = it }.tokens }; got!! to said?.takeIf { it != WAITING_YET } }) { onOpen() }
    CodeSteps(way, others)
}

@Composable
private fun PasswordCheck(prove: suspend (suspend () -> app.aurora.silo.TokenPair?) -> String?, act: String, onOpen: () -> Unit, onCancel: () -> Unit, onCode: (() -> Unit)?) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(graph.store.account?.username.orEmpty()) }
    var pass by remember { mutableStateOf("") }
    var at by remember { mutableStateOf(if (user.isEmpty()) 0 else 1) }
    var shown by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val key = remember { FocusRequester() }
    val way = remember { FocusRequester() }
    fun check() {
        if (busy) return
        if (graph.demo) { onOpen(); return }
        if (user.isBlank() || pass.isEmpty()) { error = "Type the username and the password first."; return }
        busy = true; error = null
        scope.launch {
            try { error = prove { graph.silo.login(graph.store.server.orEmpty(), user.trim(), pass) }; if (error == null) onOpen() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                error = if (e is SiloException && (e.status == 401 || e.status == 400)) "That username and password don’t match." else friendly(e)
            } finally { busy = false }
        }
    }
    BackHandler(enabled = phone) { phone = false }
    T(if (graph.demo) "The demo has no account. Press “$act”." else "Use the username and password you use for Silo.", Type.body)
    Gap(h = 16.dp)
    SignInFields(user, pass, at, shown, onField = { at = it })
    Gap(h = 12.dp)
    if (phone) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PhoneSignIn { u, p -> user = u; pass = p; at = 1; phone = false; check() }
        PillButton("Use the TV’s keyboard", onClick = { phone = false }, focusRequester = way)
    } else Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Keyboard(onKey = { if (at == 0) user += it else pass += it }, onBackspace = { if (at == 0) user = user.dropLast(1) else pass = pass.dropLast(1) }, extended = true, firstKey = key)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(if (busy) "Checking…" else if (at == 0) "Next" else act, onClick = { if (at == 0 && !graph.demo) at = 1 else check() })
            PillButton(if (shown) "Hide password" else "Show password", if (shown) Icons.eyeOff else Icons.eye, onClick = { shown = !shown })
            if (!graph.demo) PillButton("Type on your phone", Icons.phone, onClick = { phone = true })
            if (onCode != null) PillButton("Use a code", onClick = onCode)
            PillButton("Go back", onClick = onCancel)
        }
    }
    Box(Modifier.height(32.dp), contentAlignment = Alignment.BottomStart) { error?.let { T(it, Type.meta, color = G.alert) } }
    LaunchedEffect(phone) { if (phone) way.focusSoon() else key.focusSoon() }
}
