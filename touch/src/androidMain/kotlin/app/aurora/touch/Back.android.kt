package app.aurora.touch

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException

/**
 * Android's Back key and swipe. The page leaves to the right, so a swipe from the left edge takes it along all the way; from the right
 * edge the finger goes against it, and the page only leans out, as far as Android's own do.
 */
@Composable
actual fun SystemBack(enabled: Boolean, drag: BackDrag, onBack: () -> Unit) { val scope = rememberCoroutineScope(); PredictiveBackHandler(enabled) { steps ->
    try {
        steps.collect { drag.follow(it.progress * if (it.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else 0.28f) }
        onBack()
    } catch (e: CancellationException) {
        drag.letGo(scope)
        throw e
    }
} }
