@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.aurora.touch

import androidx.compose.runtime.Composable
import androidx.compose.ui.backhandler.PredictiveBackHandler
import kotlinx.coroutines.CancellationException

/** The swipe from the screen's edge, as every iPhone app has it. The page follows the finger all the way. */
@Composable
actual fun SystemBack(enabled: Boolean, drag: BackDrag, onBack: () -> Unit) = PredictiveBackHandler(enabled) { steps ->
    try {
        steps.collect { drag.at = it.progress }
        onBack()
    } catch (e: CancellationException) {
        drag.at = 0f
        throw e
    }
}
