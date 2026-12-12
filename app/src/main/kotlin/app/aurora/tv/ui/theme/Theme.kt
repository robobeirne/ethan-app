package app.aurora.tv.ui.theme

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
import app.aurora.tv.R

/*
 * Aurora's 10-foot design system.
 *
 * Fire TV renders 1080p at xhdpi: the canvas is 960 x 540 dp and 1 dp is
 * 2 px. Sizes below are chosen for a viewer about three metres away.
 */
object G {
    // Colour: a night-sky ground, white ink, and one accent for progress, badges and Top 10:
    // aurora green, or the red of the Classic look.
    val ground: Color get() = if (Look.classic) Color(0xFF0F0F10) else Color(0xFF0B0C10)
    val surface = Color(0xFF1C1C1E)
    val surfaceHi = Color(0xFF2A2A2D)
    val scrim = Color(0xD90F0F10)
    val ink = Color(0xFFF5F5F2)
    val inkDim = Color(0xFFCACAC5)
    val muted = Color(0xFFA2A2A7)
    val line = Color(0x33F5F5F2)
    val accent: Color get() = if (Look.classic) Color(0xFFE8473B) else aurora
    /** Ink for text and icons that sit on [accent]. */
    val onAccent: Color get() = if (Look.classic) Color.White else Color(0xFF04241A)
    /** The aurora's own colours: the green of its near curtain, the violet of the far one, and the ice between. */
    val aurora = Color(0xFF52E8B4)
    val auroraIce = Color(0xFF45C8F2)
    val auroraFar = Color(0xFF9B7BFF)
    /** [accent] as a line that runs from green to ice: progress bars and the player's track. */
    val accentLine: androidx.compose.ui.graphics.Brush get() =
        if (Look.classic) androidx.compose.ui.graphics.SolidColor(accent) else androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(aurora, auroraIce))
    /** Errors and warnings keep red, whatever the accent. */
    val alert = Color(0xFFFF6B5E)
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
    val cardRadius = 8.dp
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

/** Round and friendly: Kids mode's own face. */
val Rounded = FontFamily(Font(R.font.fredoka_medium, FontWeight.Medium), Font(R.font.fredoka_semibold, FontWeight.SemiBold))

/** Condensed capitals, as on a cinema marquee: the Lounge's names, countdowns and big numbers. */
val Marquee = FontFamily(Font(R.font.demo_bebas_neue, FontWeight.Normal))

/**
 * The colour of the artwork in focus, lifted to a light a ring can wear. Cards hand it over as
 * focus lands on them; the focus halo and the rail's marker follow. Off, both stay the app's own.
 */
object Aura {
    var on by androidx.compose.runtime.mutableStateOf(true)
    var color by androidx.compose.runtime.mutableStateOf(G.aurora)
        private set
    /** True once a picture has lent its colour: until then the sky keeps its own. */
    var lit by androidx.compose.runtime.mutableStateOf(false)
        private set

    /** Takes a picture's mood colour, as [Color], and keeps a bright, saturated cousin of it. */
    fun take(mood: Color) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (mood.red * 255).toInt(), (mood.green * 255).toInt(), (mood.blue * 255).toInt()), hsv)
        hsv[1] = hsv[1].coerceIn(0.4f, 0.8f); hsv[2] = 0.96f
        color = Color(android.graphics.Color.HSVToColor(hsv)); lit = true
    }

    /** Back to the app's own colour: a new profile, or a page with no artwork. */
    fun rest() { lit = false }

    /** The accent to draw with now. */
    val accent: Color get() = if (on && lit) color else G.accent
}

/** Today, for pages that follow the calendar. Tests set the day. */
object Today {
    @Volatile var now: () -> java.time.LocalDate = { java.time.LocalDate.now() }
    val date: java.time.LocalDate get() = now()
    /** The time of day, for greetings and for when a film would end. Tests set it too. */
    @Volatile var clock: () -> java.time.LocalTime = { java.time.LocalTime.now() }
    val time: java.time.LocalTime get() = clock()

    /** "Good evening": the hour's own hello. */
    fun greeting(at: java.time.LocalTime = time): String = when (at.hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
}

/**
 * The type scale. The reading face has six sizes: 14, 15, 18, 22, 28 and 40. The display face
 * has six of its own: 24, 30, 36, 50, 84 and 150. Weight and colour carry the rest. Nothing a
 * person reads is under 14, which is 28 pixels on a 1080p screen. A count inside a badge may
 * be smaller: it is part of the badge's drawing. TypeScaleTest holds every screen to this.
 */
object Type {
    /** Sizes text may take: the reading face, then the display face. */
    val READING = listOf(14, 15, 18, 22, 28, 40)
    val DISPLAY = listOf(24, 30, 36, 50, 84, 150)

    private val base = TextStyle(fontFamily = Inter, color = G.ink, letterSpacing = 0.sp)
    val display = base.copy(fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
    val headline = base.copy(fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
    /** Between a title and a headline: keypads, and Simple mode's larger words. */
    val lead = base.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
    val title = base.copy(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
    val body = base.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, color = G.inkDim)
    val meta = base.copy(fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, color = G.inkDim)
    val label = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val caption = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = G.muted)
    /** The marquee face. It draws capitals only; set the size where it is used. */
    val marquee = TextStyle(fontFamily = Marquee, color = G.ink, fontSize = 50.sp, lineHeight = 50.sp, letterSpacing = 1.sp)
    /** Page headings: the condensed display face. The font draws lower case as capitals. */
    val page = TextStyle(fontFamily = Marquee, color = G.ink, fontSize = 36.sp, lineHeight = 38.sp, letterSpacing = 0.8.sp)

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
