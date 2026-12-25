package app.aurora.touch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.aurora.silo.DeviceLoginStart
import app.aurora.silo.SiloException
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.PillButton
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Which server this device is signed in to, by the name it gives itself. Read while it answers, so a
 * new address can be told from a new server on the day the old one is silent.
 */
internal object KnownServer {
    private const val KEY = "server.known"

    fun id(env: TouchEnv): String? = env.keep[KEY]?.split('\n')?.takeIf { it.size == 2 && it[0] == env.store.server }?.get(1)?.ifBlank { null }
    fun put(env: TouchEnv, server: String, id: String) { env.keep[KEY] = "$server\n$id" }

    suspend fun learn(env: TouchEnv) {
        val at = env.store.server ?: return
        if (env.demo || id(env) != null) return
        val id = try { env.silo.identity(at).serverId } catch (e: CancellationException) { throw e } catch (e: Exception) { return }
        if (env.store.server == at) put(env, at, id)
    }

    /** What stands at [to]: the server we know, another one, or null when nothing answers there. */
    suspend fun sameAt(env: TouchEnv, to: String): Boolean? {
        val id = try { env.silo.identity(to).serverId } catch (e: CancellationException) { throw e } catch (e: Exception) { return null }
        return id == id(env)
    }

    /** The same server at a new address: the sign-in, the downloads and what waits to go up all stay. */
    suspend fun move(env: TouchEnv, to: String) {
        val id = id(env)
        env.offline?.movedTo(to) ?: run { env.store.server = to }
        if (id != null) put(env, to, id)
    }
}

/** A new address for the server. The same server there keeps everything; another one asks once before it signs out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerSheet(onClose: () -> Unit, onMoved: () -> Unit) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val leave = rememberLeave(forgot = false)
    val now = env.store.server.orEmpty()
    var text by remember { mutableStateOf(now.removePrefix("https://")) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun go() {
        if (busy) return
        val to = serverAddress(text)
        if (to.substringAfter("://").isBlank()) { error = "Type your server's address."; return }
        if (to == now) { onClose(); onMoved(); return }
        busy = true; error = null
        scope.launch {
            when (KnownServer.sameAt(env, to)) {
                null -> error = "No Silo server answers at ${to.substringAfter("://")}. Check the address."
                true -> { KnownServer.move(env, to); onClose(); Notice.show("Now at ${to.substringAfter("://")}. You are still signed in."); onMoved() }
                false -> { onClose(); leave(to) }
            }
            busy = false
        }
    }
    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(24.dp)) {
            T("Change server", Type.lead, Modifier.semantics { heading() })
            Gap(h = 4.dp)
            T("The same server at a new address keeps your sign-in and your downloads.", Type.meta, maxLines = 3)
            Gap(h = 16.dp)
            SignField(text, { text = it; error = null }, "Server address", Modifier, KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go), KeyboardActions(onGo = { go() }), hint = "silo.example.com")
            error?.let { T(it, Type.meta, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = G.alert, maxLines = 3) }
            Gap(h = 16.dp)
            PillButton(if (busy) "Looking for it" else "Go to this address", primary = true, onClick = { go() })
        }
    }
}

/** A name to type, for something new. [onName] answers with what went wrong, or null once it is made. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NameSheet(title: String, field: String, does: String, onClose: () -> Unit, onName: suspend (String) -> String?) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun go() {
        val name = text.trim()
        if (busy) return
        if (name.isEmpty()) { error = "Give it a name first."; return }
        busy = true; error = null
        scope.launch { val said = onName(name); busy = false; if (said == null) onClose() else error = said }
    }
    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(24.dp)) {
            T(title, Type.lead, Modifier.semantics { heading() })
            Gap(h = 16.dp)
            SignField(text, { text = it; error = null }, field, Modifier, KeyboardOptions(imeAction = ImeAction.Done), KeyboardActions(onDone = { go() }))
            error?.let { T(it, Type.meta, Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = G.alert, maxLines = 3) }
            Gap(h = 16.dp)
            PillButton(if (busy) "One moment" else does, primary = true, onClick = { go() })
        }
    }
}

/**
 * Makes a collection of the profile's own. A server or a profile that may not leads to the web page,
 * where whoever may can do it.
 */
@Composable
internal fun NewCollection(onClose: () -> Unit, onMade: (app.aurora.silo.PersonalCollection) -> Unit) {
    val env = LocalEnv.current
    val browser = LocalUriHandler.current
    NameSheet("New collection", "Name", "Create", onClose) { name ->
        try { onMade(env.catalog.createCollection(name)); null }
        catch (e: CancellationException) { throw e }
        catch (e: SiloException) {
            val server = env.store.server
            if (e.status in listOf(403, 404, 405, 501) && server != null && !env.demo) {
                Ask.put(Ask.Question("Make it on the web page", "Your server lets nobody make a collection from here.", listOf(Ask.Choice("Open the web page") {
                    runCatching { browser.openUri((if (server.startsWith("http://")) "http://" else "https://") + webAddress(server, "collections")) }.onFailure { Notice.show("No browser opened.") }
                })))
                null
            } else if (e.status == 409) "There is a collection by that name already." else "Your server did not make it. Try again."
        }
        catch (e: Exception) { "Your server did not make it. Try again." }
    }
}

/** Sign-in without a password typed here: a code, approved where the person is signed in already. The browser on this device will do. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CodeSheet(server: String, onClose: () -> Unit, onIn: suspend () -> Unit) {
    val env = LocalEnv.current
    val browser = LocalUriHandler.current
    var code by remember { mutableStateOf<DeviceLoginStart?>(null) }
    var said by remember { mutableStateOf("Waiting for you to approve it.") }
    var fault by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableStateOf(0) }
    LaunchedEffect(server, round) {
        code = null; fault = null
        var open: DeviceLoginStart? = null
        try {
            val start = env.silo.startDeviceLogin(server)
            open = start; code = start; said = "Waiting for you to approve it."
            val since = TimeSource.Monotonic.markNow()
            var wait = start.interval.coerceAtLeast(2)
            while (since.elapsedNow() < start.expiresIn.seconds) {
                delay(wait * 1000L)
                val p = try { env.silo.pollDeviceLogin(server, start.deviceCode) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    if (e is SiloException && e.status in 400..499 && e.status != 429 && e.status != 408) throw e
                    said = "Your server isn’t answering. Still trying."; wait = (wait + 2).coerceAtMost(15); continue
                }
                if (p.tokens != null) {
                    open = null
                    // Who approved it chose a profile there: it opens here at once.
                    if (p.profileId.isNotEmpty() && p.profileToken.isNotEmpty()) {
                        env.store.profileToken = p.profileToken
                        env.store.profile = runCatching { env.silo.profiles().firstOrNull { it.id == p.profileId } }.getOrNull()
                    }
                    onIn(); return@LaunchedEffect
                }
                when (p.status) {
                    "denied", "rejected" -> { open = null; fault = "The code was declined on the other device."; return@LaunchedEffect }
                    "expired" -> break
                }
                said = if (p.opened) "The code is open there. Approve it to finish." else "Waiting for you to approve it."
                wait = p.pollAfter.coerceIn(2, 15)
            }
            open = null; fault = "This code has run out."
        } catch (e: CancellationException) {
            // Closed before anyone approved it: the server need not keep the code.
            open?.let { c -> Notice.scope.launch { runCatching { env.silo.cancelDeviceLogin(server, c.deviceCode) } } }
            throw e
        } catch (e: SiloException) {
            fault = if (e.status in listOf(403, 404, 405, 501)) "This server gives no codes. Sign in with your password." else failureText(e)
        } catch (e: Exception) { fault = failureText(e) }
    }
    LowSheet(onClose) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars).padding(24.dp)) {
            T("Sign in from another device", Type.lead, Modifier.semantics { heading() })
            Gap(h = 12.dp)
            val c = code; val f = fault
            when {
                f != null -> {
                    T(f, Type.body, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 4)
                    Gap(h = 16.dp)
                    PillButton("Get a new code", primary = true, onClick = { round++ })
                }
                c == null -> T("Asking your server for a code", Type.body)
                else -> {
                    T("Where you are signed in already, open", Type.meta)
                    T(c.verificationUri.removePrefix("https://").removePrefix("http://"), Type.title, maxLines = 2)
                    Gap(h = 12.dp)
                    T("and type this code", Type.meta)
                    T(c.userCode.let { u -> if ('-' in u) u else u.chunked(4).joinToString(" ") }, Type.display, maxLines = 1)
                    Gap(h = 12.dp)
                    T(said, Type.meta, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 2)
                    Gap(h = 16.dp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Approve it in this browser", onClick = { runCatching { browser.openUri(c.verificationUriComplete.ifBlank { c.verificationUri }) }.onFailure { Notice.show("No browser opened.") } })
                    }
                }
            }
        }
    }
}
