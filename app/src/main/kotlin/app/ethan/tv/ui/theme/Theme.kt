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
import app.ethan.tv.R

/*
 * Ethan's 10-foot design system.
 *
 * Fire TV renders 1080p at xhdpi: the canvas is 960 x 540 dp and 1 dp is
 * 2 px. Sizes below are chosen for a viewer about three metres away.
 */
object G {
    // Colour: warm black ground, bone ink, one accent for progress and the active state.
    val ground = Color(0xFF0B0A09)
    val surface = Color(0xFF1A1816)
    val surfaceHi = Color(0xFF26231F)
    val scrim = Color(0xCC0B0A09)
    val ink = Color(0xFFF3EFE9)
    val inkDim = Color(0xFFC9C2B8)
    val muted = Color(0xFF8C877F)
    val line = Color(0x33F3EFE9)
    val accent = Color(0xFFFF5A3C)
    val focus = Color(0xFFFFFFFF)
    val good = Color(0xFF5FD08A)

    // Layout: TV safe area is 5% of each edge.
    val safeX = 48.dp
    val safeTop = 27.dp
    val safeBottom = 27.dp

    // Cards
    val cardW = 176.dp
    val cardH = 99.dp // 16:9
    val cardGap = 10.dp
    val cardRadius = 6.dp
    val focusScale = 1.1f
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
    val meta = base.copy(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, color = G.inkDim)
    val label = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val caption = base.copy(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, color = G.muted)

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
