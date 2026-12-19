package app.aurora.touch

import app.aurora.touch.design.G
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aurora.silo.Profile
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
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun go() {
        if (busy) return
        val address = if (fixed) env.builtInServer else serverAddress(server)
        if (address.removePrefix("https://").removePrefix("http://").isBlank()) { error = "Type your server's address."; return }
        if (user.isBlank() || password.isEmpty()) { error = "Type your username and password."; return }
        busy = true; error = null
        scope.launch {
            try {
                env.silo.login(address, user.trim(), password)
                env.demo = false
                nav.reset(afterSignIn(env))
            } catch (e: Throwable) {
                error = signInFailure(e)
            } finally { busy = false }
        }
    }

    app.aurora.touch.design.SkyBox(drift = true) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).widthIn(max = 420.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            app.aurora.touch.design.BrandMark(60.dp)
            Spacer(Modifier.height(14.dp))
            app.aurora.touch.design.T(env.brandName, app.aurora.touch.design.Type.marquee, size = 46.sp)
            app.aurora.touch.design.T("for your Silo server", app.aurora.touch.design.Type.meta)
            Spacer(Modifier.height(28.dp))
            if (!fixed) {
                OutlinedTextField(
                    server, { server = it }, label = { Text("Server address") }, singleLine = true,
                    placeholder = { Text("silo.example.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
            }
            OutlinedTextField(
                user, { user = it }, label = { Text("Username") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                password, { password = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { go() }),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp)) }
            Spacer(Modifier.height(20.dp))
            Button(onClick = ::go, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text(if (busy) "Signing in…" else "Sign in") }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { env.demo = true; nav.reset(Gate.Profiles) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Try the demo library") }
        }
    } }
}

/** One profile with no PIN opens straight away, as a one-person household expects. */
suspend fun afterSignIn(env: TouchEnv): Gate {
    val only = runCatching { env.catalog.profiles() }.getOrDefault(emptyList()).singleOrNull()
    if (only != null && !only.hasPin) { env.store.profileToken = null; env.store.profile = only; return Gate.Library }
    return Gate.Profiles
}

private val avatarColours = listOf(0xFFE4572E, 0xFF17BEBB, 0xFFF3A712, 0xFF7D5BA6, 0xFF43AA8B, 0xFF5BC0EB).map { Color(it) }

@Composable
fun ProfilesScreen() {
    val env = LocalEnv.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad(env.demo) { env.catalog.profiles() }
    var pinFor by remember { mutableStateOf<Profile?>(null) }

    fun choose(p: Profile, token: String?) {
        env.store.profileToken = token
        env.store.profile = p
        nav.reset(Gate.Library)
    }

    app.aurora.touch.design.SkyBox(drift = true) { Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        app.aurora.touch.design.T("Who's watching?", app.aurora.touch.design.Type.page, size = 36.sp)
        Spacer(Modifier.height(28.dp))
        when (val s = load.state) {
            Load.Waiting -> Waiting()
            is Load.Failed -> Problem(s.message, onRetry = load::retry)
            is Load.Done -> LazyVerticalGrid(
                GridCells.Adaptive(110.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.widthIn(max = 640.dp).weight(1f),
            ) {
                items(s.value, key = { it.id }) { p ->
                    Column(
                        Modifier.clickable { if (p.hasPin && !env.demo) pinFor = p else choose(p, null) }.semantics { contentDescription = p.name },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val colour = avatarColours[(p.name.hashCode() and 0x7fffffff) % avatarColours.size]
                        Box(Modifier.size(88.dp).clip(CircleShape).background(colour), contentAlignment = Alignment.Center) {
                            Text(p.name.take(1).uppercase(), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Text(p.name, modifier = Modifier.padding(top = 8.dp), maxLines = 1)
                        if (p.hasPin) Text("PIN", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        TextButton(onClick = { scope.launch { if (!env.demo) env.silo.logout(); env.demo = false; nav.reset(Gate.SignIn) } }) {
            Text(if (env.demo) "Leave the demo" else "Sign out")
        }
    } }

    pinFor?.let { p ->
        var pin by remember(p) { mutableStateOf("") }
        var wrong by remember(p) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pinFor = null },
            title = { Text("PIN for ${p.name}") },
            text = {
                Column {
                    OutlinedTextField(
                        pin, { v -> pin = v.filter { it.isDigit() }.take(8) }, singleLine = true, label = { Text("PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    )
                    wrong?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val r = runCatching { env.catalog.verifyPin(p.id, pin) }
                        val ok = r.getOrNull()
                        when {
                            ok?.valid == true -> { pinFor = null; choose(p, ok.profileToken) }
                            r.isFailure -> wrong = failureText(r.exceptionOrNull()!!)
                            else -> { wrong = "That PIN is not right."; pin = "" }
                        }
                    }
                }) { Text("Open") }
            },
            dismissButton = { TextButton(onClick = { pinFor = null }) { Text("Cancel") } },
        )
    }
}

/** Sign-in's own words: a refused password is not an ended sign-in. The TV app says the same. */
internal fun signInFailure(e: Throwable): String =
    if (e is app.aurora.silo.SiloException && (e.status == 401 || e.status == 400)) "That username and password don't match." else failureText(e)
