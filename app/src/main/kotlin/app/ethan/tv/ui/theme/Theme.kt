package app.ethan.tv.ui.theme

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.ethan.tv.R

/*
 * Ethan's 10-foot design system.
 *
 * Fire TV renders 1080p at xhdpi: the canvas is 960 x 540 dp and 1 dp is
 * 2 px. Sizes below are chosen for a viewer about three metres away.
 */
object G {
    // Colour: near-black ground, white ink, one red accent for progress, badges and Top 10.
    val ground = Color(0xFF0F0F10)
    val surface = Color(0xFF1C1C1E)
    val surfaceHi = Color(0xFF2A2A2D)
    val scrim = Color(0xD90F0F10)
    val ink = Color(0xFFF5F5F2)
    val inkDim = Color(0xFFCACAC5)
    val muted = Color(0xFFA2A2A7)
    val line = Color(0x33F5F5F2)
    val accent = Color(0xFFE8473B)
    val focus = Color(0xFFFFFFFF)
    val good = Color(0xFF46C96E)
    val fair = Color(0xFFF0B43C)
    val poor = Color(0xFFE5574B)

    // Layout: TV safe area is 5% of each edge. Content starts right of the collapsed rail.
    val safeX = 48.dp
    val safeTop = 27.dp
    val safeBottom = 27.dp
    val railW = 64.dp
    val contentX = 84.dp

    // Cards: five and a half landscape tiles per row at rest, the density people asked for.
    val cardW = 164.dp
    val cardH = 92.dp // 16:9
    val posterW = 104.dp
    val posterH = 156.dp // 2:3
    val cardGap = 10.dp
    val cardRadius = 6.dp
    val focusScale = 1.06f
    val focusRing = 2.dp

    // Motion, in milliseconds
    const val fast = 150
    const val normal = 220
    const val slow = 400
    /** How long focus must rest on a card before its preview or detail expands. */
    const val dwell = 700L
    /** How long the billboard waits before its preview plays. */
    const val previewDelay = 3000L
}

/**
 * Reduced motion: no focus zoom, no drifting artwork, no autoplaying previews.
 * On when the profile asks, or when Fire OS animations are off (Accessibility).
 */
object Motion {
    var reduced by androidx.compose.runtime.mutableStateOf(false)

    fun refresh(context: android.content.Context, setting: Boolean) {
        val scale = runCatching { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
        reduced = setting || scale == 0f
    }

    /** [ms], or nothing when motion is reduced. */
    fun ms(ms: Int) = if (reduced) 0 else ms
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

/** Four sizes do nearly all the work; weight carries the rest. */
object Type {
    private val base = TextStyle(fontFamily = Inter, color = G.ink, letterSpacing = 0.sp)
    val display = base.copy(fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
    val headline = base.copy(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
    val title = base.copy(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
    val body = base.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, color = G.inkDim)
    val meta = base.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, color = G.inkDim)
    val label = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val caption = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = G.muted)

    /** For text over artwork: a soft shadow keeps it legible on bright frames. */
    val overArt = Shadow(Color(0x99000000), blurRadius = 8f)
}

@Composable
fun T(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    size: TextUnit = TextUnit.Unspecified,
    weight: FontWeight? = null,
    shadow: Boolean = false,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(
            TextStyle(
                color = color,
                textAlign = align ?: TextAlign.Unspecified,
                fontSize = size,
                fontWeight = weight,
                shadow = if (shadow) Type.overArt else null,
            )
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
