package app.aurora.touch

import app.aurora.silo.look.whose
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aurora.silo.Profile
import app.aurora.touch.design.Face
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.Icons
import app.aurora.touch.design.SkyBox
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import app.aurora.touch.design.tap
import kotlinx.coroutines.launch

/** Sign-in: the server, then the login. A built-in server skips the first field. */
@Composable
fun SignInScreen() {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val fixed = env.builtInServer.isNotBlank()
    var server by remember { mutableStateOf(env.store.server?.removePrefix("https://")?.removePrefix("http://").orEmpty()) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var plain by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // The server ended a child's sign-in, or Simple mode's: here too only a grown-up gets on. Leaving the app locks it again.
    var opened by remember { mutableStateOf(false) }
    OnLeave { opened = false }
    val held = !opened && Locked.on(env, nav.gate)
    val known = remember(held) { if (held) env.silo.username else null }

    /** The same person's pages again after a new sign-in. Another account, or a profile with a PIN, begins at the profiles. */
    suspend fun back(was: Profile?): Gate {
        if (was == null) return afterSignIn(env)
        val same = runCatching { env.catalog.profiles().firstOrNull { it.id == was.id } }
        if (same.isSuccess && (same.getOrNull() == null || was.hasPin)) return Gate.Profiles
        env.store.profileToken = null; env.store.profile = was
        return Gate.Library
    }

    fun go() {
        if (busy) return
        val address = if (fixed) env.builtInServer else serverAddress(server)
        if (address.removePrefix("https://").removePrefix("http://").isBlank()) { error = "Type your server's address."; return }
        val name = known ?: user.trim()
        if (name.isBlank() || password.isEmpty()) { error = if (known != null) "Type the password." else "Type your username and password."; return }
        busy = true; error = null
        scope.launch {
            try {
                // A new sign-in forgets who was watching, so that is read before it.
                val was = env.store.profile.takeIf { held }
                env.silo.login(address, name, password)
                env.demo = false
                nav.reset(if (held) back(was) else afterSignIn(env))
            } catch (e: Throwable) {
                error = signInFailure(e)
            } finally { busy = false }
        }
    }

    var code by remember { mutableStateOf<String?>(null) }
    fun ask() {
        val address = if (fixed) env.builtInServer else serverAddress(server)
        if (address.substringAfter("://").isBlank()) { error = "Type your server's address first."; return }
        error = null; code = address
    }
    val mark: @Composable () -> Unit = {
        app.aurora.touch.design.BrandMark(60.dp)
        Spacer(Modifier.height(16.dp))
        app.aurora.touch.design.T(env.brandName, app.aurora.touch.design.Type.display)
        app.aurora.touch.design.T("for your Silo server", app.aurora.touch.design.Type.meta)
    }
    val fields: @Composable () -> Unit = {
        if (held) {
            app.aurora.touch.design.T("You were signed out", app.aurora.touch.design.Type.lead, align = TextAlign.Center)
            Gap(h = 4.dp)
            app.aurora.touch.design.T("Ask a grown-up to type the Silo password. Everything is as you left it.", app.aurora.touch.design.Type.body, align = TextAlign.Center, maxLines = 4)
            Gap(h = 24.dp)
        }
        if (!fixed && !held) {
            SignField(server, { server = it }, "Server address", Modifier, KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next), hint = "silo.example.com")
            Spacer(Modifier.height(12.dp))
        }
        // A password manager fills both fields by these names. In a child's hands it fills nothing: a grown-up types.
        if (known == null) SignField(user, { user = it }, "Username", Modifier.semantics { contentType = ContentType.Username }, KeyboardOptions(imeAction = ImeAction.Next))
        if (known == null) Spacer(Modifier.height(12.dp))
        SignField(
            password, { password = it }, if (known != null) "Password of $known" else "Password", Modifier.semantics { if (held) unfilled() else contentType = ContentType.Password },
            KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go), KeyboardActions(onGo = { go() }), hidden = !plain,
            end = { androidx.compose.material3.IconButton(onClick = { plain = !plain }) { androidx.compose.material3.Icon(if (plain) Icons.eyeOff else Icons.eye, if (plain) "Hide the password" else "Show the password", Modifier.size(22.dp)) } },
        )
        error?.let { Text(app.aurora.touch.design.curled(it), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp)) }
    }
    val buttons: @Composable () -> Unit = {
        WideButton(if (busy) "Signing in" else "Sign in", primary = true) { go() }
        Spacer(Modifier.height(12.dp))
        if (held) WideButton("Other ways to sign in") { if (!busy) GrownUps.ask(env, "It opens the whole sign-in page.") { opened = true } }
        else WideButton("Sign in from another device") { if (!busy) ask() }
        if (!held) Spacer(Modifier.height(12.dp))
        if (!held) WideButton("Try the demo library") { if (!busy) { env.demo = true; nav.reset(Gate.Profiles) } }
    }

    app.aurora.touch.design.SkyBox(drift = true) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // A phone on its side: what is typed at the left, the button that ends it at the right, both in view.
        if (app.aurora.touch.design.lowWindow()) androidx.compose.foundation.layout.Row(
            Modifier.safeDrawingPadding().imePadding().widthIn(max = 800.dp).padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { fields() }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                app.aurora.touch.design.T(env.brandName, app.aurora.touch.design.Type.page)
                Spacer(Modifier.height(16.dp))
                buttons()
            }
        } else Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).widthIn(max = 420.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            mark()
            Spacer(Modifier.height(32.dp))
            fields()
            Spacer(Modifier.height(24.dp))
            buttons()
        }
    } }
    code?.let { at -> CodeSheet(at, { code = null }) { env.demo = false; val gate = if (env.store.profile != null) Gate.Library else afterSignIn(env); code = null; nav.reset(gate) } }
}

/** A field of the sign-in page: a solid plate, so the sky never shines through what is typed, with the look's colour round it while it is in use. */
@Composable
internal fun SignField(
    text: String, onText: (String) -> Unit, name: String, modifier: Modifier, keys: KeyboardOptions, act: KeyboardActions = KeyboardActions.Default,
    hint: String? = null, hidden: Boolean = false, end: (@Composable () -> Unit)? = null,
) {
    var on by remember { mutableStateOf(false) }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(G.rCard)
    androidx.compose.material3.TextField(
        text, onText, label = { Text(name) }, singleLine = true, placeholder = hint?.let { { Text(it) } }, trailingIcon = end,
        visualTransformation = if (hidden) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = keys, keyboardActions = act, shape = shape,
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = G.surfaceHi, unfocusedContainerColor = G.surface, cursorColor = G.accent, focusedTextColor = G.ink, unfocusedTextColor = G.ink,
            focusedLabelColor = G.inkDim, unfocusedLabelColor = G.inkDim, focusedPlaceholderColor = G.muted, unfocusedPlaceholderColor = G.muted,
            focusedTrailingIconColor = G.inkDim, unfocusedTrailingIconColor = G.inkDim,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().onFocusChanged { on = it.isFocused }.border(if (on) 2.dp else 1.dp, if (on) G.lit(G.accent) else G.fill(0.14f), shape),
    )
}

/** One profile with no PIN opens straight away, as a one-person household expects. A child's waits on its page, where a PIN for the grown-ups is asked for first. */
suspend fun afterSignIn(env: TouchEnv): Gate {
    val only = runCatching { env.catalog.profiles() }.getOrDefault(emptyList()).singleOrNull()
    if (only != null && !only.hasPin && !KidsMode.opensFor(env, only)) { env.store.profileToken = null; env.store.profile = only; return Gate.Library }
    return Gate.Profiles
}

/** The digits a profile's PIN had when it last opened, so the pad opens on the last one. The PIN itself is never kept. */
private fun pinLength(id: String) = "pin.length.$id"

/**
 * "Who's watching?": the faces in the middle of the page, as many to a line as fit. A profile with a
 * PIN opens the app's own pad. Where the account has a child, leaving asks for a grown-up first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen() {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val load = rememberLoad(env.demo) { env.catalog.profiles() }
    var pinFor by remember { mutableStateOf<Profile?>(null) }
    val leave = rememberSignOut()
    val browser = androidx.compose.ui.platform.LocalUriHandler.current
    val wide = windowWide() >= 600 && windowHigh() >= 480
    val face = if (wide) 128.dp else 88.dp

    fun choose(p: Profile, token: String?) {
        val go = { env.store.profileToken = token; env.store.profile = p; nav.reset(Gate.Library) }
        // The grown-up still holds the device: a PIN is asked for before a child's pages open, never in them.
        if (KidsMode.opensFor(env, p)) GrownUps.before(env, then = go) else go()
    }

    val all = (load.state as? Load.Done)?.value
    // A list that has not come says nothing of who lives here: then what this device remembers counts.
    val held = all?.any { it.isChild || KidsMode.opensFor(env, it) } ?: Locked.on(env, Gate.Profiles)
    SkyBox(drift = true) {
        when (val s = load.state) {
            Load.Waiting -> Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                T("Who's watching?", Type.display, align = TextAlign.Center)
            }
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            // A little above the middle, where the eye takes the middle to be.
            is Load.Done -> BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = maxHeight * 0.16f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    T("Who's watching?", Type.display, Modifier.semantics { heading() }, align = TextAlign.Center)
                    Gap(h = if (wide) 48.dp else 32.dp)
                    FlowRow(Modifier.widthIn(max = 840.dp), horizontalArrangement = Arrangement.spacedBy(if (wide) 32.dp else 16.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        s.value.forEach { p ->
                            val locked = p.hasPin && !env.demo
                            Column(
                                Modifier.width(face + 24.dp).tap(p.name + if (locked) ", has a PIN" else "", null, "Watch as ${p.name}") { if (locked) pinFor = p else choose(p, null) }.padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Face(p.name, face, id = p.id)
                                Gap(h = 12.dp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (locked) { Icon(Icons.lock, null, Modifier.size(16.dp), tint = G.inkDim); Gap(w = 4.dp) }
                                    T(p.name, Type.title, maxLines = 2, align = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 8.dp).heightIn(min = 48.dp)
                .tap(if (env.demo) "Leave the demo" else "Sign out", null) { if (env.demo || !held) leave() else GrownUps.ask(env, "It opens Sign out.") { leave() } }.padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) { T(if (env.demo) "Leave the demo" else "Sign out", Type.label, color = G.inkDim) }
    }
    pinFor?.let { p ->
        PadSheet("PIN for ${p.name}", "Enter the PIN", env.keep[pinLength(p.id)]?.toIntOrNull(), hide = true, guard = "profile:${p.id}",
            forgot = {
                Ask.put(Ask.Question("Forgot the PIN?", "The PIN of ${p.name} is kept on your Silo server. Change it on the server's web page, under Profiles, or ask whoever runs the server.",
                    env.store.server?.takeIf { !env.demo }.let { server -> if (server == null) emptyList() else listOf(Ask.Choice("Open the web page") {
                        runCatching { browser.openUri((if (server.startsWith("http://")) "http://" else "https://") + webAddress(server, "profiles")) }.onFailure { Notice.show("No browser opened. Go to ${webAddress(server, "profiles")}") }
                    }) }, no = "Close"))
            }, onClose = { pinFor = null }) { typed ->
            try {
                val r = env.catalog.verifyPin(p.id, typed)
                if (r.valid) { env.keep[pinLength(p.id)] = typed.length.toString(); pinFor = null; choose(p, r.profileToken); null }
                else { env.keep[pinLength(p.id)] = ""; "Wrong PIN. Try again." }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
                if ((e as? app.aurora.silo.SiloException)?.status == 429) "Too many tries. ${whose(p.name)} profile is locked for five minutes." else failureText(e)
            }
        }
    }
}

/** Sign-in's own words: a refused password is not an ended sign-in. The TV app says the same. */
internal fun signInFailure(e: Throwable): String =
    if (e is app.aurora.silo.SiloException && (e.status == 401 || e.status == 400)) "That username and password don't match." else failureText(e)
