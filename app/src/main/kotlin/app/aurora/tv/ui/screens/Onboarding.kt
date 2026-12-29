package app.aurora.tv.ui.screens

import app.aurora.silo.look.whose
import app.aurora.tv.ui.components.CardRow
import app.aurora.tv.Brand
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.focus.onFocusChanged
import app.aurora.tv.ui.components.focusSoon
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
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
import app.aurora.tv.ui.components.Avatar
import app.aurora.tv.ui.components.Centered
import app.aurora.tv.ui.components.Faces
import app.aurora.tv.ui.components.ErrorPanel
import app.aurora.tv.ui.components.Focusable
import app.aurora.tv.ui.components.Gap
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

/** Brand panel shared by the sign-in pages: the mark, a heading and one line of help. */
@Composable
private fun OnboardingFrame(heading: String, help: String, right: @Composable () -> Unit) {
    app.aurora.tv.ui.theme.SkyBox(drift = true) {
        Row(Modifier.fillMaxSize().padding(start = G.titleX, end = G.safeX, top = G.safeTop + 16.dp, bottom = G.safeTop + 16.dp)) {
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
    if (signInShut(graph)) { KidsSignedOut(); return }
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
fun SignInScreen(server: String, name: String?, expired: Boolean = false) {
    val graph = LocalGraph.current
    if (signInShut(graph)) { KidsSignedOut(); return }
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    // On the family server people sign in with the login they were sent, so that form comes first.
    var usePassword by rememberSaveable { mutableStateOf(server == Brand.SERVER) }
    // A page further, never a fresh start: Back returns here, and the pages kept for after the sign-in are kept still.
    val otherServer: () -> Unit = { if (nav.stack.getOrNull(nav.stack.lastIndex - 1) == Route.Connect) nav.back() else nav.go(Route.Connect) }
    val same = remember { graph.store.server == server }
    // Signing in forgets who was watching. A child's TV goes on as the child's, and never to the row of everybody's faces.
    val child = remember { graph.store.profile.takeIf { graph.kids && same } }

    suspend fun finish() {
        if (!same) nav.forgetLeft()
        // One profile with no PIN goes straight to Home, as a single-person household expects.
        // A profile approved on the phone is used as is.
        if (graph.store.profile != null && graph.store.profileToken != null) { nav.begin(graph.store.profile?.id); return }
        val all = runCatching { graph.silo.profiles() }.getOrDefault(emptyList())
        // After a sign-in that ran out, whoever was watching carries on without being asked who they are.
        val only = all.firstOrNull { it.id == (nav.leftBy ?: child?.id) } ?: all.singleOrNull() ?: child.takeIf { all.isEmpty() }
        if (only != null && !only.hasPin) become(graph, nav, only) else nav.reset(Route.Profiles)
    }

    BackHandler(enabled = usePassword) { usePassword = false }

    if (!usePassword) {
        val way = rememberCodeWay(server) { p ->
            if (p.profileId.isNotEmpty() && p.profileToken.isNotEmpty()) {
                graph.store.profileToken = p.profileToken
                graph.store.profile = runCatching { graph.silo.profiles().firstOrNull { it.id == p.profileId } }.getOrNull()
                graph.profileChanged()
            }
            finish()
        }
        val how = "On your phone or computer, open the link or scan the code, then approve this Fire TV."
        OnboardingFrame(if (expired) "Your sign-in has expired" else "Sign in to ${name ?: "Silo"}", if (expired) "Sign in again to carry on. $how" else how) {
            CodeSteps(way) { fr ->
                PillButton("Use a password instead", onClick = { usePassword = true }, focusRequester = fr)
                PillButton("Use another server", onClick = otherServer)
            }
        }
    } else {
        var user by rememberSaveable { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var field by remember { mutableStateOf(0) }
        var shown by remember { mutableStateOf(false) }
        var phone by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        val key = remember { FocusRequester() }
        val way = remember { FocusRequester() }
        fun signIn() {
            if (busy) return
            if (user.isBlank() || pass.isEmpty()) { error = if (user.isBlank()) "Type your username first." else "Type your password first."; return }
            busy = true; error = null
            scope.launch {
                try { graph.silo.login(server, user.trim(), pass); finish() } catch (e: Exception) {
                    error = if (e is SiloException && (e.status == 401 || e.status == 400)) "That username and password don’t match." else friendly(e)
                } finally { busy = false }
            }
        }
        BackHandler(enabled = phone) { phone = false }
        OnboardingFrame(if (expired) "Your sign-in has expired" else "Sign in with a password", (if (expired) "Sign in again to carry on. " else "") + "Use the username and password you use for Silo.") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SignInFields(user, pass, field, shown, onField = { field = it; error = null })
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (phone) Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        PhoneSignIn { u, p -> user = u; pass = p; field = 1; phone = false; signIn() }
                        PillButton("Use the TV’s keyboard", onClick = { phone = false }, focusRequester = way)
                    } else {
                        Keyboard(
                            onKey = { error = null; if (field == 0) user += it else pass += it },
                            onBackspace = { if (field == 0) user = user.dropLast(1) else pass = pass.dropLast(1) },
                            extended = true, firstKey = key,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(if (field == 0) "Next" else if (busy) "Signing in…" else "Sign in", onClick = { if (field == 0) field = 1 else signIn() })
                            PillButton(if (shown) "Hide password" else "Show password", if (shown) Icons.eyeOff else Icons.eye, onClick = { shown = !shown })
                            PillButton("Type on your phone", Icons.phone, onClick = { phone = true })
                            PillButton("Use a code", onClick = { usePassword = false })
                            PillButton("Use another server", onClick = otherServer)
                        }
                    }
                }
                Box(Modifier.height(24.dp)) { error?.let { T(it, Type.meta, color = G.alert, maxLines = 1) } }
            }
            LaunchedEffect(phone) { if (phone) way.focusSoon() else key.focusSoon() }
        }
    }
}

/** Signing in with a code approved on a phone: the code on show, what is said of it, and why there is none. */
internal class CodeWay {
    var code by mutableStateOf<app.aurora.silo.DeviceLoginStart?>(null)
    var status by mutableStateOf(WAITING)
    var failure by mutableStateOf<Throwable?>(null)
    var round by mutableStateOf(0)
    /** Said over the next code, when the last one led nowhere. */
    var before: String? = null
    fun again() { round++ }
}

/** Asks [server] for a code and waits for it to be approved. [onIn] takes the sign-in. */
@Composable
internal fun rememberCodeWay(
    server: String,
    /** Runs one look at the server. It answers with what came back and, where a sign-in came that is no use here, with why. */
    poll: suspend (ask: suspend () -> app.aurora.silo.DeviceLoginPoll) -> Pair<app.aurora.silo.DeviceLoginPoll, String?> = { ask -> ask() to null },
    onIn: suspend (app.aurora.silo.DeviceLoginPoll) -> Unit,
): CodeWay {
    val graph = LocalGraph.current
    val way = remember(server) { CodeWay() }
    val take by androidx.compose.runtime.rememberUpdatedState(onIn)
    val look by androidx.compose.runtime.rememberUpdatedState(poll)
    LaunchedEffect(way, way.round) {
        way.failure = null; way.code = null
        way.status = way.before ?: WAITING
        way.before = null
        try {
            val start = graph.silo.startDeviceLogin(server)
            way.code = start
            val deadline = System.currentTimeMillis() + start.expiresIn * 1000L
            var wait = start.interval.coerceAtLeast(2)
            while (System.currentTimeMillis() < deadline) {
                delay(wait * 1000L)
                // One lost answer says nothing about the code, which is still good: ask again a little later.
                val (p, no) = try { look { graph.silo.pollDeviceLogin(server, start.deviceCode) } } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    if (e is SiloException && e.status in 400..499 && e.status != 429 && e.status != 408) break
                    way.status = "Your server isn’t answering. Still trying…"; wait = (wait + 2).coerceAtMost(15); continue
                }
                if (way.status.startsWith("Your server")) way.status = WAITING
                if (no != null) { way.before = no; way.round++; return@LaunchedEffect }
                if (p.tokens != null) { take(p); return@LaunchedEffect }
                when (p.status) {
                    "denied", "rejected" -> { way.before = "The last code was declined on your phone. This is a new one."; way.round++; return@LaunchedEffect }
                    "expired" -> break
                }
                if (p.opened) way.status = "Code opened. Approve on your phone to finish."
                wait = p.pollAfter.coerceIn(2, 15)
            }
            way.round++ // code expired: show a fresh one without making the person ask
        } catch (e: Exception) { if (e is CancellationException) throw e; way.failure = e }
    }
    return way
}

/** The two steps of a code sign-in with its picture beside them, and under them the [others]: the other ways in, on every state of the page. */
@Composable
internal fun CodeSteps(way: CodeWay, others: @Composable (first: FocusRequester) -> Unit) {
    val f = way.failure
    val c = way.code
    val fr = remember { FocusRequester() }
    val again = remember { FocusRequester() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.width(300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                f != null -> {
                    T("Can’t get a code", Type.title)
                    T(friendly(f), Type.meta, maxLines = 4)
                    Gap(h = 8.dp)
                    PillButton("Try again", Icons.restart, onClick = way::again, focusRequester = again)
                }
                // The place of the code is kept, so the buttons under it never move.
                c == null -> Column(Modifier.height(168.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Spinner(24.dp); Gap(w = 12.dp); T("Asking for a code…", Type.meta) }
                    // Why the last code led nowhere stands here from the start, not only once the next one has come.
                    if (way.status != WAITING) T(way.status, Type.meta, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = G.inkDim, maxLines = 3)
                }
                else -> {
                    T("1. Go to", Type.meta)
                    T(c.verificationUri.removePrefix("http://").removePrefix("https://"), Type.title, maxLines = 2)
                    Gap(h = 8.dp)
                    T("2. Enter this code", Type.meta)
                    T(c.userCode.chunked(4).joinToString(" "), Type.display, size = 40.sp, weight = FontWeight.ExtraBold)
                    Gap(h = 4.dp)
                    T(way.status, Type.meta, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = G.inkDim, maxLines = 2)
                }
            }
            Gap(h = 8.dp)
            others(fr)
        }
        if (c != null && f == null) QrCode(c.verificationUriComplete, Modifier.size(180.dp))
    }
    LaunchedEffect(f != null) { if (f != null) again.focusSoon() else fr.focusSoon() }
}

// ---------------------------------------------------------------- Profiles

@Composable
fun ProfilesScreen() {
    val graph = LocalGraph.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    // The faces this TV knows stand at once. At the door there is always the one who watched last, with the server gone too.
    val door = nav.door
    val loader = rememberLoader(graph.demo, initial = graph.store.household.ifEmpty { listOfNotNull(graph.store.profile.takeIf { door != app.aurora.tv.Door.Asks.Nothing }) }.ifEmpty { null }) { graph.household() }
    // What the last profile removed is told to the server while that profile is still the one speaking.
    LaunchedEffect(Unit) { app.aurora.tv.ui.components.Undo.flush() }
    var pinFor by remember { mutableStateOf(graph.store.profile.takeIf { door == app.aurora.tv.Door.Asks.Pin }) }
    // In Simple mode and in Kids mode the door shows one face, their own: the others would be a way out.
    var shut by remember { mutableStateOf(door != app.aurora.tv.Door.Asks.Nothing && (graph.settings.simpleMode || graph.kids)) }
    var grown by remember { mutableStateOf(false) }

    // Still the same person, with no PIN between: their pages are where they were.
    fun choose(p: Profile, token: String? = null) = if (nav.door != app.aurora.tv.Door.Asks.Nothing && p.id == graph.store.profile?.id && !p.hasPin) nav.begin(p.id) else become(graph, nav, p, token)

    // The first time a child's profile opens, a grown-up may set the PIN that leads back out.
    var offer by remember { mutableStateOf<Profile?>(null) }
    fun open(p: Profile) { offer = null; if (p.hasPin) pinFor = p else choose(p) }

    val leaving: @Composable () -> Unit = {
        if (shut) { if (!graph.settings.simpleMode) PillButton("Grown-ups", app.aurora.tv.ui.components.Icons.lock, onClick = { grown = true }) }
        else PillButton(if (graph.demo) "Leave the demo" else "Sign out", onClick = {
            val leave: () -> Unit = { scope.launch { if (graph.demo) graph.enterDemo(false) else runCatching { graph.silo.logout() }; nav.reset(Route.Connect) } }
            if (graph.demo) leave()
            else app.aurora.tv.ui.components.Confirm.ask("Sign out of this TV?", "Everyone here will need the username and password, or a code, to come back.", "Sign out" to leave, stay = "Stay signed in")
        })
    }

    // The sky wears the colour of the profile in focus: move along the row and the light follows.
    var lit by remember { mutableStateOf<Color?>(null) }
    app.aurora.tv.ui.theme.SkyBox(drift = true, tint = lit) {
        when (val l = loader.load) {
            Load.Loading -> Centered { Spinner() }
            // A server that moved is mended by signing out and typing its new address, so that way stands here too.
            is Load.Failed -> Centered { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (shut && graph.kids) KidsTrouble(l.error, loader::retry, onPass = { shut = false }) else { ErrorPanel(l.error, loader::retry); Gap(h = 16.dp); leaving() }
            } }
            is Load.Ready -> {
                val first = remember { FocusRequester() }
                var held by remember { mutableStateOf(false) }
                val profiles = if (shut) listOfNotNull(l.value.firstOrNull { it.id == graph.store.profile?.id } ?: graph.store.profile) else l.value
                // Few faces stand large. A big household gets a size that shows six at once.
                val face = if (profiles.size <= 5) 136.dp else 112.dp
                Column(Modifier.fillMaxSize().padding(top = G.safeTop + 16.dp, bottom = G.safeBottom).onFocusChanged { held = it.hasFocus }, horizontalAlignment = Alignment.CenterHorizontally) {
                    BrandMark(size = 40.dp)
                    // The question and the faces sit a little above the middle, where the eye takes the middle to be.
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(0.8f))
                    T(app.aurora.tv.ui.theme.Today.greeting() + ".", Type.title, color = G.inkDim, weight = FontWeight.Medium)
                    Gap(h = 4.dp)
                    T("Who’s watching?", Type.page)
                    if (loader.stale != null) { Gap(h = 4.dp); T("Your server isn’t answering", Type.label, color = G.inkDim) }
                    Gap(h = 32.dp)
                    // Scrolls when a household has more profiles than fit, centred when it doesn't.
                    val at = profiles.indexOfFirst { it.id == graph.store.profile?.id }.coerceAtLeast(0)
                    CardRow(
                        Modifier.fillMaxWidth(),
                        state = androidx.compose.foundation.lazy.rememberLazyListState((at - 2).coerceAtLeast(0)),
                        contentPadding = PaddingValues(horizontal = G.safeX, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                    ) {
                        items(profiles.size, key = { profiles[it].id }) { i ->
                            val p = profiles[i]
                            ProfileTile(p, if (i == at) first else null, size = face, onFocus = { lit = Faces.of(graph.settings, p.id) }) {
                                if (offersPin(graph, p)) offer = p else open(p)
                            }
                        }
                    }
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    leaving()
                }
                // A first request made while the page before is still turning away can fail, and then nothing holds focus:
                // on the Cube Back did nothing until a direction key was pressed. Ask until the page holds it, for up to 3 s.
                LaunchedEffect(Unit) {
                    first.focusSoon()
                    repeat(30) { if (held || pinFor != null || offer != null) return@LaunchedEffect; kotlinx.coroutines.delay(100); if (!held && pinFor == null && offer == null) first.focusSoon() }
                }
            }
        }
        PinOffer(offer, onStay = { offer = null }, onOpen = ::open)
        pinFor?.let { p -> ProfilePin(p, onCancel = { pinFor = null }) { token -> pinFor = null; choose(p, token) } }
        if (grown) GrownUpGate(remember { GrownUpSum.of(System.currentTimeMillis() / 60_000) }, onCancel = { grown = false }) { grown = false; shut = false }
    }
}

/** This TV now belongs to [p]: every page starts again as theirs. */
internal fun become(graph: app.aurora.tv.Graph, nav: app.aurora.tv.ui.nav.Navigator, p: Profile, token: String? = null) {
    graph.store.profileToken = token
    graph.store.profile = p
    graph.profileChanged()
    nav.begin(p.id)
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
                e.isOffline -> PinOutcome.Problem("Can’t reach your Silo server. Check it is running, then try again.")
                else -> PinOutcome.Problem(e.message)
            }
        }
    }
}

/** One profile: its face, with the name and at most one line under it. In focus it grows, and on the picker it lights the sky. */
@Composable
internal fun ProfileTile(p: Profile, fr: FocusRequester?, size: Dp, note: String? = null, onFocus: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val line = note ?: if (p.isChild && !p.name.equals("Kids", true)) "Kids" else null
    Column(Modifier.width(size + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Focusable(onClick, Modifier.size(size), shape = CircleShape, scale = 1.08f, focusRequester = fr, onFocus = { focused = it; if (it) onFocus() }, label = listOfNotNull(p.name, line, "PIN".takeIf { p.hasPin }).joinToString(", ")) {
                Avatar(p, size)
            }
            // The lock hangs on the rim, outside the ring's clip, so the name under the face stays on its middle.
            if (p.hasPin) app.aurora.tv.ui.components.LockBadge(size, Modifier.align(Alignment.BottomEnd))
        }
        Gap(h = if (size < 100.dp) 8.dp else 12.dp)
        T(p.name, if (size < 100.dp) Type.label else Type.title, color = if (focused) G.ink else G.inkDim, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.Center)
        if (line != null) T(line, Type.caption, Modifier.wrapContentWidth(unbounded = true), color = if (note != null) G.accent else G.muted, maxLines = 1)
    }
}

/** The mark and the name, as they stand on the first-run pages. */
@Composable
internal fun BrandMark(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // The drawing keeps air round itself: cut away here, so the mark stands on the page's edge and close to the name.
        Box(Modifier.size(size * 0.46f, size), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.mark), null, Modifier.requiredSize(size).offset(x = -size * 0.028f)) }
        Gap(w = size * 0.26f)
        T(Brand.MARK, Type.title, size = (size.value * 0.78f).sp, weight = FontWeight.ExtraBold)
        if (Brand.TAG.isNotEmpty()) {
            Gap(w = 8.dp)
            T(Brand.TAG, Type.title, size = (size.value * 0.78f).sp, weight = FontWeight.ExtraBold)
        }
    }
}

private const val WAITING = "Waiting for you to approve…"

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
 * A profile's PIN. One of known length (the last one that worked on this TV) is sent as soon as it is
 * complete; otherwise Unlock sends it, so a six-digit PIN never burns an attempt at four.
 */
@Composable
private fun PinPad(p: Profile, knownLength: Int?, onCancel: () -> Unit, verify: suspend (String) -> PinOutcome) {
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pause = pinPause(ProfileTries.now[p.id].orEmpty())
    val shut = pause > 0
    fun submit() {
        if (busy || shut || pin.isEmpty()) return
        busy = true
        scope.launch {
            when (val r = verify(pin)) {
                PinOutcome.Ok -> ProfileTries.now.remove(p.id)
                PinOutcome.Wrong -> {
                    val left = ProfileTries.wrong(p.id)
                    message = if (left <= 0) null else if (left == 1) "Wrong PIN. One try left." else "Wrong PIN. $left tries left."
                    delay(350); pin = ""
                }
                PinOutcome.Locked -> { ProfileTries.lock(p.id); message = null; pin = "" }
                is PinOutcome.Problem -> message = r.message
            }
            busy = false
        }
    }
    CodePad(
        if (shut) "Too many tries. Wait ${PinTries.words(pause)}." else message ?: "Enter ${whose(p.name)} PIN",
        wrong = shut || message != null, typed = if (pin.length > 12) pin.take(12) else pin, slots = maxOf(knownLength ?: 4, minOf(pin.length, 12)),
        onDigit = { d -> if (!busy && pin.length < MAX_PIN) { message = null; pin += d; if (knownLength != null && pin.length == knownLength) submit() } },
        onDelete = { pin = pin.dropLast(1); message = null }, onCancel = onCancel,
        foot = if (shut) "The pad opens again by itself." else if (busy) "Checking…" else "Press Unlock when done. Back cancels.", done = "Unlock", onDone = ::submit, closed = shut,
    )
}

/** Wrong guesses at each profile's own PIN. Silo counts them too and shuts the profile for five minutes at the fifth: the pad says so before and after. */
internal object ProfileTries {
    val now = androidx.compose.runtime.mutableStateMapOf<String, String>()
    fun lock(id: String) { now[id] = "${PinTries.FREE}:${pinClock() + PinTries.NEXT_MS}" }
    /** One more wrong guess. The tries that are left. */
    fun wrong(id: String): Int {
        val (n, until) = now[id].orEmpty().split(':').let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to (it.getOrNull(1)?.toLongOrNull() ?: 0L) }
        // A lock that has run out starts the count again, as it does on the server.
        val next = if (until > 0L) 1 else n + 1
        if (next >= PinTries.FREE) lock(id) else now[id] = "$next:0"
        return PinTries.FREE - next
    }
}

/** The username and the password as two boxes. [at] is the one the keyboard types in. */
@Composable
internal fun SignInFields(user: String, pass: String, at: Int, shown: Boolean, onField: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Focusable({ onField(0) }, shape = RoundedCornerShape(G.rSmall), scale = 1f, label = "Username, " + user.ifEmpty { "empty" }) { Field(user.ifEmpty { "Username" }, user.isEmpty(), 220.dp, at == 0) }
        Focusable({ onField(1) }, shape = RoundedCornerShape(G.rSmall), scale = 1f, label = "Password, ${pass.length} characters") {
            Field(if (pass.isEmpty()) "Password" else if (shown) pass else "•".repeat(pass.length), pass.isEmpty(), 220.dp, at == 1)
        }
    }
}

/** Signing in from a phone: a code opens a page on the phone, and what is typed there arrives here. */
@Composable
internal fun PhoneSignIn(onLogin: (String, String) -> Unit) {
    val keys = remember { app.aurora.tv.PhoneKeys(signIn = true) }
    val url = remember { keys.start() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { keys.stop() } }
    LaunchedEffect(keys) { keys.login.collect { l -> if (l != null) onLogin(l.first, l.second) } }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        if (url != null) QrCode(url, Modifier.size(200.dp))
        T(if (url != null) "Scan with your phone’s camera, type your username and password there, and press Send. Your phone needs the same Wi-Fi as this Fire TV. What you type crosses it encrypted."
          else "This Fire TV is on no home network, so a phone can’t reach it.", Type.body, Modifier.width(240.dp))
    }
}
