package app.aurora.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.onFillData
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.aurora.silo.SiloException
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Proof that a grown-up holds the device: the account's password, which children do not know, checked by the
 * server. It opens the grown-ups' door where there is neither PIN nor screen lock, and with the screen lock it
 * leads from a forgotten PIN to a new one. Nothing is signed out and nothing is lost on the way.
 */
internal object Proof {
    private class Asked(val line: String, val then: () -> Unit)

    private const val GUARD = "password"
    private var asked by mutableStateOf<Asked?>(null)
    internal val waits: Boolean get() = asked != null
    /** What a new PIN is for, while its pad stands. */
    private var fresh by mutableStateOf<((String) -> Unit)?>(null)

    /** How long the question for the password waits for whoever went to look it up, in seconds. */
    const val WAITS = 120
    /** Tests set their own clocks. One runs while the app does; the other goes on while the device sleeps, but can be set. */
    var clock: kotlin.time.TimeSource = kotlin.time.TimeSource.Monotonic
    var wall: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() }
    private var left: Pair<kotlin.time.TimeMark, Long>? = null

    /** The app changed hands: what was proved to one is not proved to the next. */
    fun drop() { asked = null; fresh = null; left = null }

    /** The app left the screen. What was proved ends here; a question nobody answered yet proves nothing and may wait. */
    fun leave() { fresh = null; left = if (asked != null) clock.markNow() to wall() else null }

    /** It came back. The question closes when that took too long by either clock, or when the clock was set back. */
    fun back() {
        val (mark, at) = left ?: return
        left = null
        if (mark.elapsedNow().inWholeSeconds >= WAITS || (wall() - at) !in 0 until WAITS * 1000L) asked = null
    }

    /** Asks for the password, then runs [then]. [line] says what it opens. */
    fun password(line: String, then: () -> Unit) { asked = Asked(line, then) }

    /** From "Forgot the PIN?" to a new one, by the screen lock or the password. [simple]: Simple mode's PIN, else the grown-ups'. */
    fun forgot(env: TouchEnv, simple: Boolean, then: () -> Unit) {
        fun pick() {
            fresh = { hash ->
                if (simple) Prefs.chooseSimple(true, hash) else Prefs.chooseGrownPin(hash)
                PadGuard.opened(if (simple) "simple" else "grown")
                Notice.show("The new PIN works from now on")
                then()
            }
        }
        fun ask() = password("It leads to a new PIN. You stay signed in, and your downloads stay here.") { pick() }
        val lock = env.deviceLock() ?: return ask()
        Ask.put(Ask.Question("Forgot the PIN?", "Show that it is you, then choose a new one. You stay signed in, and your downloads stay here.",
            listOf(Ask.Choice("Use the screen lock") { lock { pick() } }, Ask.Choice("Use the Silo password") { ask() })))
    }

    /** Drawn by the app's root, over whatever asked. */
    @Composable
    fun Host() {
        OnLeave(::back, ::leave)
        asked?.let { a -> PasswordSheet(a.line, { asked = null }) { asked = null; a.then() } }
        fresh?.let { use -> PinSetUp("Choose a new PIN", "Four digits a child won't guess.", { fresh = null }) { use(it) } }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun PasswordSheet(line: String, onClose: () -> Unit, onPass: () -> Unit) {
        val env = LocalEnv.current
        val scope = rememberCoroutineScope()
        val known = remember { env.silo.username }
        var name by remember { mutableStateOf("") }
        var typed by remember { mutableStateOf("") }
        var plain by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var wrong by remember { mutableStateOf<String?>(null) }
        var rest by remember { mutableStateOf(PadGuard.left(GUARD)) }
        LaunchedEffect(rest > 0) { while (rest > 0) { kotlinx.coroutines.delay(500); rest = PadGuard.left(GUARD) } }
        val ready = !busy && rest == 0 && typed.isNotEmpty() && (known != null || name.isNotBlank())
        var check by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
        // The sheet may outlast a look at a password manager. What was typed does not, nor does an answer still on its way.
        OnLeave { check?.cancel(); check = null; busy = false; typed = ""; plain = false }
        fun send() {
            if (!ready) return
            busy = true; wrong = null
            check = scope.launch {
                try {
                    val right = env.silo.checkPassword(typed, known ?: name)
                    if (right) { PadGuard.opened(GUARD); onPass() }
                    else { PadGuard.missed(GUARD); rest = PadGuard.left(GUARD); typed = ""; wrong = if (known != null) "That is not the password." else "That name and password don't match this account." }
                } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                    wrong = when {
                        e is SiloException && e.isOffline -> "Your server can't be reached, and only it knows the password. Try again once you are connected."
                        e is SiloException && e.status == 429 -> "Too many tries. Wait a few minutes."
                        else -> failureText(e)
                    }
                } finally { busy = false }
            }
        }
        LowSheet(onClose) {
            Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 24.dp, vertical = 24.dp)) {
                T("Your Silo password", Type.sheet, Modifier.semantics { heading() })
                Gap(h = 8.dp)
                T(line, Type.body, color = G.inkDim, maxLines = 6)
                Gap(h = 16.dp)
                if (known == null) {
                    SignField(name, { name = it }, "Username", Modifier.fillMaxWidth().semantics { unfilled() }, KeyboardOptions(imeAction = ImeAction.Next))
                    Gap(h = 12.dp)
                }
                SignField(typed, { typed = it; wrong = null }, if (known != null) "Password of $known" else "Password", Modifier.fillMaxWidth().semantics { unfilled() },
                    KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go), KeyboardActions(onGo = { send() }), hidden = !plain,
                    end = { IconButton(onClick = { plain = !plain }) { Icon(if (plain) Icons.eyeOff else Icons.eye, if (plain) "Hide the password" else "Show the password", Modifier.size(22.dp)) } })
                val said = when { rest > 0 -> "Three wrong tries. Wait ${PadGuard.words(rest)}."; busy -> "Asking your server…"; else -> wrong }
                if (said != null) { Gap(h = 12.dp); T(said, Type.label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (busy) G.inkDim else G.alert, maxLines = 6) }
                Gap(h = 16.dp)
                WideButton("Go on", primary = true, on = ready) { send() }
                Gap(h = 8.dp)
                WideButton("Cancel") { onClose() }
            }
        }
    }
}

/**
 * A field of the grown-ups' door takes only what is typed. Whoever holds the device is asked: a password the device keeps would
 * fill itself in and prove nothing. A hidden field calls itself a password, so the filling is refused too.
 */
internal fun SemanticsPropertyReceiver.unfilled() { contentDataType = ContentDataType.None; onFillData { false } }
