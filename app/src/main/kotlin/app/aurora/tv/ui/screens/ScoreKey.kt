package app.aurora.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.aurora.silo.KeyAnswer
import app.aurora.tv.LocalGraph
import app.aurora.tv.PhoneKeys
import app.aurora.tv.ui.components.Gap
import app.aurora.tv.ui.components.Icons
import app.aurora.tv.ui.components.Keyboard
import app.aurora.tv.ui.components.PillButton
import app.aurora.tv.ui.components.QrCode
import app.aurora.tv.ui.components.Toast
import app.aurora.tv.ui.components.focusSoon
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type
import kotlinx.coroutines.launch

/** What the page says of an answer to a key. Null: the key is good and is kept. */
internal fun keyTrouble(a: KeyAnswer): String? = when (a) {
    is KeyAnswer.Good, KeyAnswer.SpentToday -> null
    KeyAnswer.Refused -> "MDBList does not know this key. Copy it from mdblist.com once more."
    KeyAnswer.NoAnswer -> "MDBList gives no answer. The key is not saved. Try again in a minute."
}

/** The viewer's own MDBList key: pasted on a phone, which sends it here encrypted, or typed with the remote. */
@Composable
internal fun ScoreKeyDialog(onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) { ScoreKeyPage(onClose) }

@Composable
internal fun ScoreKeyPage(onClose: () -> Unit) {
    val graph = LocalGraph.current
    val s = graph.settings
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    val letters = remember { FocusRequester() }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf<String?>(null) }

    fun take(key: String) {
        val k = key.trim()
        if (asking || k.isEmpty()) return
        asking = true; trouble = null
        scope.launch {
            val a = graph.mdblist.check(k)
            asking = false
            trouble = keyTrouble(a)
            if (trouble != null) return@launch
            s.mdbKey = k
            Toast.show("More scores are on." + ((a as? KeyAnswer.Good)?.perDay?.let { " MDBList allows $it requests a day." } ?: ""))
            onClose()
        }
    }

    val phone = remember { PhoneKeys(signIn = true, secretName = "MDBList key") }
    val url = remember { phone.start() }
    DisposableEffect(Unit) { onDispose { phone.stop() } }
    LaunchedEffect(phone) { phone.login.collect { l -> if (l != null) take(l.second) } }

    Box(Modifier.fillMaxSize().background(G.ground), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(400.dp)) {
                T("MDBList key", Type.title)
                Gap(h = 12.dp)
                T("1.  On your phone, sign in at mdblist.com. An account is free.", Type.body, maxLines = 3)
                Gap(h = 8.dp)
                T("2.  Open Preferences there, make an API key and copy it.", Type.body, maxLines = 3)
                Gap(h = 8.dp)
                T(if (typing) "3.  Type the key and choose Save." else if (url != null) "3.  Scan this code, paste the key and press Send. Your phone needs the same Wi-Fi as this Fire TV." else "3.  Type the key with the remote. This Fire TV is on no home network, so a phone can’t reach it.", Type.body, maxLines = 4)
                Gap(h = 16.dp)
                T(if (asking) "Asking MDBList…" else trouble.orEmpty(), Type.label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 3)
                Gap(h = 16.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (typing) PillButton("Save", Icons.check, onClick = { take(typed) })
                    else PillButton("Type it here", onClick = { typing = true }, focusRequester = first)
                    if (s.mdbKey.isNotEmpty()) PillButton("Remove the key", Icons.close, onClick = {
                        s.mdbKey = ""
                        scope.launch { graph.mdblist.forget(); Toast.show("The key is gone, and so are its scores."); onClose() }
                    })
                    PillButton("Close", onClick = onClose)
                }
            }
            if (typing) Column(Modifier.width(320.dp)) {
                T(typed.ifEmpty { "The key" }, Type.label, color = if (typed.isEmpty()) G.muted else G.ink, maxLines = 2)
                Gap(h = 12.dp)
                Keyboard(onKey = { if (typed.length < 80) typed += it }, onBackspace = { typed = typed.dropLast(1) }, extended = true, firstKey = letters, onClear = { typed = "" })
                LaunchedEffect(Unit) { letters.focusSoon() }
            } else if (url != null) Box(Modifier.padding(8.dp)) { QrCode(url, Modifier.size(220.dp)) }
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}
