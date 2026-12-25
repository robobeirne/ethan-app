package app.aurora.tv.ui.screens

import app.aurora.tv.Brand
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.focus.onFocusChanged
import app.aurora.tv.ui.components.modal
import app.aurora.tv.ui.components.focusSoon
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Profile
import app.aurora.silo.SiloException
import app.aurora.tv.LocalGraph
import app.aurora.tv.R
import app.aurora.tv.device.Discovery
import app.aurora.tv.device.FoundServer
import app.aurora.tv.ui.components.Art
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icon
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Keyboard
import app.aurora.tv.ui.components.Load
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.QrCode
import app.aurora.tv.ui.components.Spinner
import app.aurora.tv.ui.components.friendly
import app.aurora.tv.ui.components.rememberLoader
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

/** Brand panel shared by the sign-in pages: the mark, a heading and one line of help. */
@Composable
private fun OnboardingFrame(heading: String, help: String, right: @Composable () -> Unit) {
    app.aurora.tv.ui.theme.SkyBox(drift = true) {
        Row(Modifier.fillMaxSize().padding(horizontal = G.safeX, vertical = G.safeTop + 16.dp)) {
            Column(Modifier.weight(0.42f).fillMaxHeight().padding(end = 32.dp), verticalArrangement = Arrangement.Center) {
                BrandMark(size = 40.dp)
                Gap(h = 32.dp)
                T(heading, Type.page, size = 40.sp, maxLines = 3)
                Gap(h = 8.dp)
                T(help, Type.body)
            }
            Box(Modifier.weight(0.58f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) { right() }
        }
    }
}

/**
 * Drops a trailing slash and adds a scheme when none was typed: http:// for a home-network
 * address, https:// for anything on the internet, which Aurora only reaches encrypted.
 */
fun normalizeServer(raw: String): String {
    val s = raw.trim().trimEnd('/')
    if (s.startsWith("http://", true) || s.startsWith("https://", true)) return s
    val host = s.substringBefore('/').let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBeforeLast(':', it) }
    return if (app.aurora.silo.isPrivateHost(host)) "http://$s" else "https://$s"
}

// ---------------------------------------------------------------- Connect

@Composable
fun ConnectScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val found = remember { mutableStateListOf<FoundServer>() }
    var manual by rememberSaveable { mutableStateOf(false) }
    var address by rememberSaveable { mutableStateOf(graph.store.server?.removePrefix("http://")?.removePrefix("https://") ?: "") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // Some devices switch mDNS off: then the list stays empty and manual entry still works.
        runCatching { Discovery(context).servers() }.getOrNull()
            ?.catch { }
            ?.collect { list -> found.clear(); found += list }
    }

    fun connect(url: String, name: String?) {
        if (checking) return
        checking = true; error = null
        scope.launch {
            try {
                graph.silo.identity(url)
                graph.enterDemo(false)
                nav.go(Route.SignIn(url, name))
            } catch (e: Exception) {
                error = if (e is SiloException && e.status == 404) "That address answers, but not as a Silo server. Check the port." else friendly(e)
            } finally { checking = false }
        }
    }

    BackHandler(enabled = manual) { manual = false; error = null }

    OnboardingFrame(
        heading = if (manual) "Enter your server address" else "Choose your Silo server",
        help = if (manual) "Type the address you use to open Silo in a browser, for example silo.example.com, or 192.168.1.20:8096 at home."
        else "${Brand.NAME} looks for Silo on your home network. If yours is not listed, enter its address.",
    ) {
        if (!manual) {
            val builtIn = Brand.SERVER
            var inList by remember { mutableStateOf(false) }
            Column(Modifier.width(420.dp).onFocusChanged { inList = it.hasFocus }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (found.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Spinner(18.dp, G.muted); Gap(w = 12.dp); T("Searching your network…", Type.meta)
                }
                found.forEachIndexed { i, s ->
                    ChoiceRow(s.name, s.url.removePrefix("http://"), if (i == 0 && builtIn.isEmpty()) first else null) { connect(s.url, s.name) }
                }
                if (builtIn.isNotEmpty()) ChoiceRow("Family server", builtIn.removePrefix("https://").removePrefix("http://"), first) { connect(builtIn, null) }
                ChoiceRow("Enter address manually", null, if (found.isEmpty() && builtIn.isEmpty()) first else null) { manual = true }
                ChoiceRow("Explore the demo library", "See ${Brand.NAME} with sample titles, no server needed") {
                    graph.enterDemo(true); nav.reset(Route.Profiles)
                }
                error?.let { T(it, Type.meta, color = G.alert) }
            }
            // A server found later never pulls focus off the row you are on.
            LaunchedEffect(found.size) { if (!inList) first.focusSoon() }
        } else {
            val key = remember { FocusRequester() }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(address.ifEmpty { "192.168.1.20:8096" }, placeholder = address.isEmpty(), width = 420.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Keyboard(onKey = { if (address.length < 120) address += it }, onBackspace = { address = address.dropLast(1) }, extended = true, firstKey = key)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(if (checking) "Checking…" else "Connect", onClick = { if (address.isNotBlank()) connect(normalizeServer(address), null) })
                        PillButton("Back", onClick = { manual = false; error = null })
                    }
                }
                error?.let { T(it, Type.meta, color = G.alert, modifier = Modifier.width(460.dp)) }
            }
            LaunchedEffect(Unit) { key.focusSoon() }
        }
    }
}

@Composable
private fun ChoiceRow(title: String, sub: String?, fr: FocusRequester? = null, onClick: () -> Unit) {
    Focusable(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(G.rCard), scale = 1.03f, ring = false, focusRequester = fr) { f ->
        Column(Modifier.fillMaxWidth().background(if (f) G.focus else G.fill(0.08f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
            T(title, Type.label, color = if (f) G.onFocus else G.ink, maxLines = 1)
            if (sub != null) T(sub, Type.caption, color = if (f) G.onFocusDim else G.muted, maxLines = 1)
        }
    }
}

@Composable
private fun Field(text: String, placeholder: Boolean = false, width: androidx.compose.ui.unit.Dp, active: Boolean = true, label: String? = null) {
    Column {
        if (label != null) { T(label, Type.caption); Gap(h = 4.dp) }
        Box(
            Modifier.width(width).height(44.dp).clip(RoundedCornerShape(G.rSmall)).background(G.fill(0.12f))
                .border(if (active) 2.dp else 1.dp, if (active) G.ink else G.line, RoundedCornerShape(G.rSmall)).padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart,
        ) { T(text, Type.title, color = if (placeholder) G.muted else G.ink, maxLines = 1) }
    }
}

// ---------------------------------------------------------------- Sign in

@Composable
fun SignInScreen(server: String, name: String?) {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    // On the family server people sign in with the login they were sent, so that form comes first.
    var usePassword by rememberSaveable { mutableStateOf(server == Brand.SERVER) }
    val otherServer: () -> Unit = { nav.reset(Route.Connect) }

    suspend fun finish() {
        // One profile with no PIN goes straight to Home, as a single-person household expects.
        // A profile approved on the phone is used as is.
        if (graph.store.profile != null && graph.store.profileToken != null) { nav.reset(Route.Main()); return }
        val only = runCatching { graph.silo.profiles() }.getOrDefault(emptyList()).singleOrNull()
        if (only != null && !only.hasPin) {
            graph.store.profile = only
            graph.profileChanged()
            nav.reset(Route.Main())
        } else nav.reset(Route.Profiles)
    }

    BackHandler(enabled = usePassword) { usePassword = false }

    if (!usePassword) {
        var code by remember { mutableStateOf<app.aurora.silo.DeviceLoginStart?>(null) }
        var status by remember { mutableStateOf("Waiting for you to approve…") }
        var failure by remember { mutableStateOf<Throwable?>(null) }
        var round by remember { mutableStateOf(0) }
        LaunchedEffect(round) {
            failure = null
            try {
                val start = graph.silo.startDeviceLogin(server)
                code = start
                val deadline = System.currentTimeMillis() + start.expiresIn * 1000L
                var wait = start.interval.coerceAtLeast(2)
                while (System.currentTimeMillis() < deadline) {
                    delay(wait * 1000L)
                    val p = graph.silo.pollDeviceLogin(server, start.deviceCode)
                    if (p.tokens != null) {
                        if (p.profileId.isNotEmpty() && p.profileToken.isNotEmpty()) {
                            graph.store.profileToken = p.profileToken
                            graph.store.profile = runCatching { graph.silo.profiles().firstOrNull { it.id == p.profileId } }.getOrNull()
                            graph.profileChanged()
                        }
                        finish(); return@LaunchedEffect
                    }
                    when (p.status) {
                        "denied", "rejected" -> { status = "Sign-in was declined on your phone."; return@LaunchedEffect }
                        "expired" -> break
                    }
                    if (p.opened) status = "Code opened. Approve on your phone to finish."
                    wait = p.pollAfter.coerceIn(2, 15)
                }
                round++ // code expired: show a fresh one without making the person ask
            } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; failure = e }
        }
        val help = "On your phone or computer, open the link or scan the code, then approve this Fire TV."
        OnboardingFrame("Sign in to ${name ?: "Silo"}", help) {
            val f = failure
            when {
                f != null -> ErrorPanel(f, onRetry = { round++ })
                code == null -> Spinner()
                else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    val c = code!!
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        T("1. Go to", Type.meta)
                        T(c.verificationUri.removePrefix("http://").removePrefix("https://"), Type.title, maxLines = 2, modifier = Modifier.width(300.dp))
                        Gap(h = 8.dp)
                        T("2. Enter this code", Type.meta)
                        T(c.userCode.chunked(4).joinToString(" "), Type.display, size = 40.sp, weight = FontWeight.ExtraBold)
                        Gap(h = 4.dp)
                        T(status, Type.meta, color = G.muted, modifier = Modifier.width(300.dp))
                        Gap(h = 8.dp)
                        val fr = remember { FocusRequester() }
                        PillButton("Use a password instead", onClick = { usePassword = true }, focusRequester = fr)
                        PillButton("Use another server", onClick = otherServer)
                        LaunchedEffect(Unit) { fr.focusSoon() }
                    }
                    QrCode(c.verificationUriComplete, Modifier.size(180.dp))
                }
            }
        }
    } else {
        var user by rememberSaveable { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var field by remember { mutableStateOf(0) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        val key = remember { FocusRequester() }
        OnboardingFrame("Sign in with a password", "Use the username and password you use for Silo. Codes are safer on a shared TV.") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Focusable({ field = 0 }, shape = RoundedCornerShape(G.rSmall), scale = 1f, ring = false) {
                        Field(user.ifEmpty { "Username" }, user.isEmpty(), 220.dp, field == 0)
                    }
                    Focusable({ field = 1 }, shape = RoundedCornerShape(G.rSmall), scale = 1f, ring = false) {
                        Field(if (pass.isEmpty()) "Password" else "•".repeat(pass.length), pass.isEmpty(), 220.dp, field == 1)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Keyboard(
                        onKey = { if (field == 0) user += it else pass += it },
                        onBackspace = { if (field == 0) user = user.dropLast(1) else pass = pass.dropLast(1) },
                        extended = true, firstKey = key,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(if (field == 0) "Next" else if (busy) "Signing in…" else "Sign in", onClick = {
                            if (field == 0) { field = 1; return@PillButton }
                            if (busy || user.isBlank() || pass.isEmpty()) return@PillButton
                            busy = true; error = null
                            scope.launch {
                                try { graph.silo.login(server, user.trim(), pass); finish() } catch (e: Exception) {
                                    error = if (e is SiloException && (e.status == 401 || e.status == 400)) "That username and password don't match." else friendly(e)
                                } finally { busy = false }
                            }
                        })
                        PillButton("Use a code", onClick = { usePassword = false })
                        PillButton("Use another server", onClick = otherServer)
                    }
                }
                error?.let { T(it, Type.meta, color = G.alert) }
            }
            LaunchedEffect(Unit) { key.focusSoon() }
        }
    }
}

// ---------------------------------------------------------------- Profiles

internal val avatarColors = listOf(0xFFE4572E, 0xFF17BEBB, 0xFFF3A712, 0xFF7D5BA6, 0xFF43AA8B, 0xFF5BC0EB).map { Color(it) }

@Composable
fun ProfilesScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val loader = rememberLoader(graph.demo) { graph.catalog.profiles() }
    // What the last profile removed is told to the server while that profile is still the one speaking.
    LaunchedEffect(Unit) { app.aurora.tv.ui.components.Undo.flush() }
    var pinFor by remember { mutableStateOf<Profile?>(null) }

    fun choose(p: Profile, token: String? = null) = become(graph, nav, p, token)

    // The sky wears the colour of the profile in focus: move along the row and the light follows.
    var lit by remember { mutableStateOf<Color?>(null) }
    app.aurora.tv.ui.theme.SkyBox(drift = true, tint = lit) {
        BrandMark(Modifier.align(Alignment.TopStart).padding(start = G.safeX, top = G.safeTop + 8.dp))
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner() }
            is Load.Failed -> Centered { ErrorPanel(l.error, loader::retry) }
            is Load.Ready -> {
                val first = remember { FocusRequester() }
                var held by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxSize().onFocusChanged { held = it.hasFocus }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    T(app.aurora.tv.ui.theme.Today.greeting() + ".", Type.title, color = G.inkDim, weight = FontWeight.Medium)
                    Gap(h = 4.dp)
                    T("Who's watching?", Type.page, size = 40.sp)
                    Gap(h = 32.dp)
                    // Scrolls when a household has more profiles than fit, centred when it doesn't.
                    val profiles = l.value
                    val at = profiles.indexOfFirst { it.id == graph.store.profile?.id }.coerceAtLeast(0)
                    androidx.compose.foundation.lazy.LazyRow(
                        Modifier.fillMaxWidth(),
                        state = androidx.compose.foundation.lazy.rememberLazyListState((at - 2).coerceAtLeast(0)),
                        contentPadding = PaddingValues(horizontal = G.safeX, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                    ) {
                        items(profiles.size, key = { profiles[it].id }) { i ->
                            val p = profiles[i]
                            val c = avatarColors[i % avatarColors.size]
                            ProfileTile(p, c, if (i == at) first else null, onFocus = { lit = c }) {
                                if (p.hasPin) pinFor = p else choose(p)
                            }
                        }
                    }
                    Gap(h = 32.dp)
                    PillButton(if (graph.demo) "Leave the demo" else "Sign out", onClick = {
                        val leave: () -> Unit = { scope.launch { if (graph.demo) graph.enterDemo(false) else runCatching { graph.silo.logout() }; nav.reset(Route.Connect) } }
                        if (graph.demo) leave()
                        else app.aurora.tv.ui.components.Confirm.ask("Sign out of this TV?", "Everyone here will need the username and password, or a code, to come back.", "Sign out" to leave, stay = "Stay signed in")
                    })
                }
                // A first request made while the page before is still turning away can fail, and then nothing holds focus:
                // on the Cube Back did nothing until a direction key was pressed. Ask until the page holds it, for up to 3 s.
                LaunchedEffect(Unit) {
                    first.focusSoon()
                    repeat(30) { if (held || pinFor != null) return@LaunchedEffect; kotlinx.coroutines.delay(100); if (!held && pinFor == null) first.focusSoon() }
                }
            }
        }
        pinFor?.let { p -> ProfilePin(p, onCancel = { pinFor = null }) { token -> pinFor = null; choose(p, token) } }
    }
}

/** This TV now belongs to [p]: every page starts again as theirs. */
internal fun become(graph: app.aurora.tv.Graph, nav: app.aurora.tv.ui.nav.Navigator, p: Profile, token: String? = null) {
    graph.store.profileToken = token
    graph.store.profile = p
    graph.profileChanged()
    nav.reset(Route.Main())
}

/** Asks for [p]'s PIN and hands the server's token to [onOpen] once it is right. */
@Composable
internal fun ProfilePin(p: Profile, onCancel: () -> Unit, onOpen: (String?) -> Unit) {
    val graph = LocalGraph.current
    PinPad(p, knownLength = graph.settings.pinLength(p.id), onCancel = onCancel) { pin ->
        try {
            val r = graph.catalog.verifyPin(p.id, pin)
            if (r.valid) { graph.settings.rememberPinLength(p.id, pin.length); onOpen(r.profileToken); PinOutcome.Ok }
            else PinOutcome.Wrong
        } catch (e: CancellationException) { throw e } catch (e: app.aurora.silo.SiloException) {
            when {
                e.status == 429 -> PinOutcome.Locked
                e.isOffline -> PinOutcome.Problem("Can't reach your Silo server. Check it is running, then try again.")
                else -> PinOutcome.Problem(e.message)
            }
        }
    }
}

/** One profile: a round face in its own colour. In focus it grows, brightens and lights the sky. */
@Composable
internal fun ProfileTile(p: Profile, color: Color, fr: FocusRequester?, size: Dp = 116.dp, note: String? = null, onFocus: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val dim by animateFloatAsState(if (focused) 1f else 0.6f, label = "profile-dim")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Focusable(onClick, Modifier.size(size), shape = CircleShape, scale = 1.12f, focusRequester = fr, onFocus = { focused = it; if (it) onFocus() }, label = listOfNotNull(p.name, note).joinToString(", ")) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(color, app.aurora.tv.ui.theme.Aurora.cousin(color).copy(alpha = 0.55f).compositeOver(color)))), contentAlignment = Alignment.Center) {
                if (p.avatarUrl != null) Art(p.avatarUrl, Modifier.fillMaxSize(), placeholder = color)
                else T(p.name.take(1).uppercase(), Type.marquee, size = if (size < 100.dp) 28.sp else 40.sp, color = Color(0xF2FFFFFF))
                if (!focused) Box(Modifier.fillMaxSize().background(Color(0x59000000)))
            }
        }
        Gap(h = 12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.hasPin) { Icon(Icons.lock, 13.dp, G.ink.copy(alpha = dim)); Gap(w = 8.dp) }
            T(p.name, if (size < 100.dp) Type.label else Type.title, color = G.ink.copy(alpha = dim), maxLines = 1)
        }
        if (note != null) T(note, Type.caption, color = G.accent) else if (p.isChild && !p.name.equals("Kids", true)) T("Kids", Type.caption)
    }
}

/** The mark and the name, as they stand on the first-run pages. */
@Composable
internal fun BrandMark(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.mark), null, Modifier.size(size))
        Gap(w = size / 3)
        T(Brand.MARK, Type.title, size = (size.value * 0.78f).sp, weight = FontWeight.ExtraBold)
        if (Brand.TAG.isNotEmpty()) {
            Gap(w = 8.dp)
            T(Brand.TAG, Type.title, size = (size.value * 0.78f).sp, weight = FontWeight.Medium, color = G.accent)
        }
    }
}

/** What a PIN check came to. Wrong guesses count on the server; five lock the profile for five minutes. */
sealed interface PinOutcome {
    data object Ok : PinOutcome
    data object Wrong : PinOutcome
    data object Locked : PinOutcome
    data class Problem(val message: String) : PinOutcome
}

/** Silo allows PINs of any length up to 72 bytes. */
const val MAX_PIN = 72

/**
 * Digits, Delete and OK. A PIN of known length (the last one that worked on this TV) is
 * sent as soon as it is complete; otherwise OK sends it, so a six-digit PIN never burns
 * an attempt at four.
 */
@Composable
private fun PinPad(p: Profile, knownLength: Int?, onCancel: () -> Unit, verify: suspend (String) -> PinOutcome) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    BackHandler { onCancel() }
    fun submit() {
        if (busy || pin.isEmpty()) return
        busy = true
        scope.launch {
            when (val r = verify(pin)) {
                PinOutcome.Ok -> {}
                PinOutcome.Wrong -> { message = "Wrong PIN. Try again."; delay(350); pin = "" }
                PinOutcome.Locked -> { message = "Too many tries. ${p.name}'s profile is locked for five minutes."; pin = "" }
                is PinOutcome.Problem -> message = r.message
            }
            busy = false
        }
    }
    fun press(d: String) {
        if (busy || pin.length >= MAX_PIN) return
        message = null; pin += d
        if (knownLength != null && pin.length == knownLength) submit()
    }
    Box(Modifier.fillMaxSize().background(G.ground.copy(alpha = 0.96f)), contentAlignment = Alignment.Center) {
        Column(Modifier.modal(), horizontalAlignment = Alignment.CenterHorizontally) {
            T(message ?: "Enter ${p.name}'s PIN", Type.headline, color = if (message != null) G.alert else G.ink)
            Gap(h = 24.dp)
            Row(Modifier.height(16.dp).semantics { contentDescription = "${pin.length} digits entered" }, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val slots = maxOf(knownLength ?: 4, minOf(pin.length, 12))
                repeat(slots) { i ->
                    Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < pin.length) G.ink else G.fill(0.20f)))
                }
                if (pin.length > 12) T("+${pin.length - 12}", Type.label)
            }
            Gap(h = 24.dp)
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "OK")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val label = when (k) { "⌫" -> "Delete"; "OK" -> "Unlock"; else -> k }
                        Focusable(
                            { when (k) { "⌫" -> { pin = pin.dropLast(1); message = null }; "OK" -> submit(); else -> press(k) } },
                            Modifier.size(64.dp, 48.dp).semantics { contentDescription = label },
                            RoundedCornerShape(G.rSmall), scale = 1f, ring = false, focusRequester = if (k == "1") first else null,
                        ) { f ->
                            Box(Modifier.fillMaxSize().background(if (f) G.focus else G.fill(0.12f)), contentAlignment = Alignment.Center) {
                                if (k == "⌫") Icon(Icons.backspace, 20.dp, if (f) G.onFocus else G.ink)
                                else T(k, Type.title, color = if (f) G.onFocus else G.ink, size = 20.sp)
                            }
                        }
                    }
                }
                Gap(h = 8.dp)
            }
            Gap(h = 8.dp)
            T(if (busy) "Checking…" else "Choose Unlock when done. Back cancels.", Type.caption)
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}
