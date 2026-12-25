package app.aurora.touch

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CancellationException

/** Android's Back key and swipe. While a finger holds the swipe, the page leans out as far as Android's own do. */
@Composable
actual fun SystemBack(enabled: Boolean, drag: BackDrag, onBack: () -> Unit) = PredictiveBackHandler(enabled) { steps ->
    try {
        steps.collect { drag.at = it.progress * 0.28f }
        onBack()
    } catch (e: CancellationException) {
        drag.at = 0f
        throw e
    }
}
