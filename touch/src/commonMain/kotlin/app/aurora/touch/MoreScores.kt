package app.aurora.touch

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.aurora.silo.ExternalRating
import app.aurora.silo.Item
import app.aurora.silo.KeyAnswer
import app.aurora.silo.MdbList
import app.aurora.touch.design.G
import app.aurora.touch.design.Gap
import app.aurora.touch.design.T
import app.aurora.touch.design.Type
import kotlinx.coroutines.launch

/** [item]'s scores from MDBList, when this device has a key. A child's page asks nothing. */
@Composable
internal fun rememberExtraScores(item: Item): List<ExternalRating> {
    val env = LocalEnv.current
    val key = Prefs.mdbKey
    val book = env.mdblist.takeIf { key.isNotEmpty() && !KidsMode.on && env.store.profile?.isChild != true && MdbList.keyOf(item) != null }
    val more by produceState(emptyList<ExternalRating>(), item.id, item.tmdbId, key, book) { value = book?.scores(item, key).orEmpty() }
    return more
}

/** Where the viewer's own MDBList key goes in, and out again. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ScoreKeySheet(onClose: () -> Unit) {
    val env = LocalEnv.current
    val scope = rememberCoroutineScope()
    val browser = LocalUriHandler.current
    var typed by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var trouble by remember { mutableStateOf("") }
    fun save() {
        val k = typed.trim(); val book = env.mdblist
        if (asking || k.isEmpty() || book == null) return
        asking = true; trouble = ""
        scope.launch {
            val a = book.check(k)
            asking = false
            when (a) {
                KeyAnswer.Refused -> trouble = "MDBList does not know this key. Copy it once more."
                KeyAnswer.NoAnswer -> trouble = "MDBList gives no answer. The key is not saved. Try again in a minute."
                is KeyAnswer.Good, KeyAnswer.SpentToday -> { Prefs.chooseMdbKey(k); Notice.show("More scores are on."); onClose() }
            }
        }
    }
    LowSheet(onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = G.gutter).padding(top = 32.dp, bottom = 24.dp)) {
            T("MDBList key", Type.sheet, Modifier.semantics { heading() })
            Gap(h = 8.dp)
            T("Sign in at mdblist.com, open Preferences and make an API key. It is free. Paste it here.", Type.body)
            Gap(h = 16.dp)
            SignField(typed, { typed = it.take(80) }, "Your key", Modifier, KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done), KeyboardActions(onDone = { save() }))
            val says = if (asking) "Asking MDBList…" else trouble
            if (says.isNotEmpty()) T(says, Type.label, Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Gap(h = 16.dp)
            WideButton("Save", primary = true) { save() }
            Gap(h = 8.dp)
            WideButton("Open mdblist.com") { runCatching { browser.openUri("https://mdblist.com/preferences/") }.onFailure { Notice.show("No browser opened.") } }
            if (Prefs.mdbKey.isNotEmpty()) {
                Gap(h = 8.dp)
                WideButton("Remove the key", danger = true) { Prefs.chooseMdbKey(""); scope.launch { env.mdblist?.forget(); Notice.show("The key is gone, and so are its scores."); onClose() } }
            }
        }
    }
}
