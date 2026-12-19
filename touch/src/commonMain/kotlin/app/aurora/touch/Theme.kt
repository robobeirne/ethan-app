package app.aurora.touch

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The aurora colours of the TV app, on a phone: a night sky with a green and violet light. */
object Sky {
    val night = Color(0xFF0A0D14)
    val surface = Color(0xFF151A24)
    val raised = Color(0xFF1E2532)
    val green = Color(0xFF4FE3B0)
    val violet = Color(0xFF8E7CFF)
    val text = Color(0xFFF2F4F8)
    val soft = Color(0xFFA9B1C2)
}

private val scheme = darkColorScheme(
    primary = Sky.green,
    onPrimary = Color(0xFF00281C),
    secondary = Sky.violet,
    onSecondary = Color.White,
    background = Sky.night,
    onBackground = Sky.text,
    surface = Sky.surface,
    onSurface = Sky.text,
    surfaceVariant = Sky.raised,
    onSurfaceVariant = Sky.soft,
    surfaceContainer = Sky.surface,
    surfaceContainerHigh = Sky.raised,
    outline = Color(0xFF3A4356),
    error = Color(0xFFFF6B6B),
)

@Composable
fun TouchTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = scheme, content = content)
