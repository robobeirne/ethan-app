package app.aurora.touch

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.aurora.touch.design.DesignRoot
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Press
import app.aurora.touch.design.reducedMotion

/** The app in the look in use, with its own answer to a finger in place of Material's grey ripple. On [stage], for the player, the lights are down. */
@Composable
fun TouchTheme(stage: Boolean = false, content: @Composable () -> Unit) {
    DesignRoot(stage) { CompositionLocalProvider(LocalIndication provides Press, LocalStill provides reducedMotion(), content = content) }
}

/** The clock and the battery sign over the page: dark on a light page, light on a dark one. */
@Composable
expect fun StatusInk(dark: Boolean)
