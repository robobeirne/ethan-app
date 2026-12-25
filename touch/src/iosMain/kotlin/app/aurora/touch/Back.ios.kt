@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package app.aurora.touch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.backhandler.PredictiveBackHandler
import kotlinx.coroutines.CancellationException

/** The swipe from the screen's edge, as every iPhone app has it. The page follows the finger all the way. */
@Composable
actual fun SystemBack(enabled: Boolean, drag: BackDrag, onBack: () -> Unit) { val scope = rememberCoroutineScope(); PredictiveBackHandler(enabled) { steps ->
    try {
        steps.collect { drag.follow(it.progress) }
        onBack()
    } catch (e: CancellationException) {
        drag.letGo(scope)
        throw e
    }
} }
