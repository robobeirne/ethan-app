package app.aurora.tv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Where the viewer was on a page, kept while another page lies over it: Back lands on the very card
 * that was opened. Each thing that opens a page wears [here] with a key of its own. [open] settles, once
 * for each time the page shows, which of them takes focus: the one left, or the first.
 */
@Stable
class Spot internal constructor(private val kept: MutableState<String?>) {
    /** Asks for focus where the page opens. */
    val focus = FocusRequester()
    /** The key left last, or null on a first visit. */
    val left: String? get() = kept.value
    /** The page was left from one of its cards, and is being come back to. */
    val returning: Boolean = kept.value != null
    // Watched, so a button that stands before the list which calls [open] learns that it was chosen.
    private var home by mutableStateOf<String?>(null)

    /** The place in [keys] that takes focus: the one left, else [first], else the start. Fixed by the first list that is not empty. */
    fun open(keys: List<String>, first: String? = null): Int {
        if (home == null || home !in keys) home = kept.value?.takeIf { it in keys } ?: first?.takeIf { it in keys } ?: keys.firstOrNull()
        return keys.indexOf(home).coerceAtLeast(0)
    }

    fun here(key: String): Modifier =
        (if (key == home) Modifier.focusRequester(focus) else Modifier).onFocusChanged { if (it.hasFocus) kept.value = key }
}

/** The [Spot] of this page. A change of [inputs] is another page: it starts afresh. */
@Composable
fun rememberSpot(vararg inputs: Any?): Spot {
    val kept = rememberSaveable(*inputs) { mutableStateOf<String?>(null) }
    return remember(kept) { Spot(kept) }
}
