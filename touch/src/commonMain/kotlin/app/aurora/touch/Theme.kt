package app.aurora.touch

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import app.aurora.touch.design.DesignRoot
import app.aurora.touch.design.G
import app.aurora.touch.design.LocalStill
import app.aurora.touch.design.Press
import app.aurora.touch.design.reducedMotion
import androidx.compose.foundation.LocalIndication

/** Material's parts (fields, switches, sheets) in the TV's colours, for what the design system does not draw itself. */
@Composable
fun TouchTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = G.accent,
        onPrimary = G.onAccent,
        secondary = G.auroraFar,
        onSecondary = Color.White,
        background = G.ground,
        onBackground = G.ink,
        surface = G.surface,
        onSurface = G.ink,
        surfaceVariant = G.surfaceHi,
        onSurfaceVariant = G.inkDim,
        surfaceContainer = G.surface,
        surfaceContainerHigh = G.surfaceHi,
        outline = Color(0xFF4A4A50),
        error = G.alert,
    )
    // Text and icons drawn straight on the sky, outside any Surface, take the ink colour: Compose's
    // own default is black, which vanished on the dark ground (the profile names, the Back arrow).
    DesignRoot { MaterialTheme(colorScheme = scheme) { CompositionLocalProvider(LocalContentColor provides G.ink, LocalIndication provides Press, LocalStill provides reducedMotion(), content = content) } }
}
