package app.aurora.touch

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.aurora.touch.design.DesignRoot
import app.aurora.touch.design.G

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
    DesignRoot { MaterialTheme(colorScheme = scheme, content = content) }
}
