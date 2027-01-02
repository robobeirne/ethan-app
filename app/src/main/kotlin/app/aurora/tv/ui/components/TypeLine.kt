package app.aurora.tv.ui.components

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
import app.aurora.tv.PhoneKeys
import app.aurora.tv.ui.theme.G
import app.aurora.tv.ui.theme.T
import app.aurora.tv.ui.theme.Type

/**
 * One line of text typed with the remote: a name, an address. With [phoneName] a phone can send it instead: the page
 * shows a code, and what the phone sends crosses the home network encrypted, as a sign-in does.
 * [check] says why a text will not do, or null. [onDone] gets the text, or null when the page was closed unchanged.
 */
@Composable
internal fun TypeLineDialog(
    title: String, help: List<String>, start: String, hint: String, phoneName: String? = null, most: Int = 120,
    check: (String) -> String? = { null }, onDone: (String?) -> Unit,
) = Dialog({ onDone(null) }, DialogProperties(usePlatformDefaultWidth = false)) { TypeLinePage(title, help, start, hint, phoneName, most, check, onDone) }

@Composable
internal fun TypeLinePage(
    title: String, help: List<String>, start: String, hint: String, phoneName: String? = null, most: Int = 120,
    check: (String) -> String? = { null }, onDone: (String?) -> Unit,
) {
    val save = remember { FocusRequester() }
    val letters = remember { FocusRequester() }
    var typed by remember { mutableStateOf(start) }
    var trouble by remember { mutableStateOf<String?>(null) }
    var byPhone by remember { mutableStateOf(false) }

    fun take(text: String) {
        val t = text.trim().take(most)
        trouble = check(t)
        if (trouble == null) onDone(t)
    }

    val phone = remember(byPhone) { if (byPhone && phoneName != null) PhoneKeys(signIn = true, secretName = phoneName) else null }
    val url = remember(phone) { phone?.start() }
    DisposableEffect(phone) { onDispose { phone?.stop() } }
    LaunchedEffect(phone) { phone?.login?.collect { l -> if (l != null) { typed = l.second.trim().take(most); byPhone = false; take(typed) } } }

    Box(Modifier.fillMaxSize().background(G.ground), contentAlignment = Alignment.Center) {
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(400.dp)) {
                T(title, Type.title)
                Gap(h = 12.dp)
                help.forEach { T(it, Type.body, maxLines = 5); Gap(h = 8.dp) }
                if (byPhone) { T(if (url != null) "Scan the code, type it on your phone and press Send. Your phone needs the same Wi-Fi as this Fire TV." else "This Fire TV is on no home network, so a phone can’t reach it.", Type.body, maxLines = 4); Gap(h = 8.dp) }
                T(trouble.orEmpty(), Type.label, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, maxLines = 3)
                Gap(h = 16.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("Save", Icons.check, onClick = { take(typed) }, focusRequester = save)
                    if (phoneName != null) PillButton(if (byPhone) "Type it here" else "Type on your phone", if (byPhone) null else Icons.phone, onClick = { byPhone = !byPhone })
                    PillButton("Close", onClick = { onDone(null) })
                }
            }
            if (byPhone) Box(Modifier.width(320.dp).padding(8.dp), contentAlignment = Alignment.Center) { if (url != null) QrCode(url, Modifier.size(220.dp)) }
            else Column(Modifier.width(320.dp)) {
                T(typed.ifEmpty { hint }, Type.label, color = if (typed.isEmpty()) G.muted else G.ink, maxLines = 3)
                Gap(h = 12.dp)
                Keyboard(onKey = { if (typed.length < most) typed += it }, onBackspace = { typed = typed.dropLast(1) }, extended = true, firstKey = letters, onClear = { typed = "" })
            }
        }
    }
    LaunchedEffect(byPhone) { (if (byPhone) save else letters).focusSoon() }
}
