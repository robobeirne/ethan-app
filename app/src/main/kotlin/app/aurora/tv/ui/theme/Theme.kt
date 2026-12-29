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
    // Colour. Every one comes from the look in use (see Look.kt), so a new look is one table and no screen.
    private val p: Palette get() = Look.now
    val ground: Color get() = p.ground
    val surface: Color get() = p.surface
    val surfaceHi: Color get() = p.surfaceHi
    /** Side panels and sheets. */
    val panel: Color get() = p.panel
    val ink: Color get() = p.ink
    val inkDim: Color get() = p.inkDim
    val muted: Color get() = p.muted
    val line: Color get() = p.ink.copy(alpha = if (p.strong) 0.6f else 0.2f)
    val accent: Color get() = p.accent
    /** Ink for text and icons that sit on [accent]. */
    val onAccent: Color get() = p.onAccent
    /** Words and shade over a picture. A light look keeps these light: a picture is always lit from behind. */
    val onArt: Color get() = p.onArt
    val onArtDim: Color get() = p.onArt.copy(alpha = if (p.strong) 0.96f else 0.78f)
    val artShade: Color get() = p.artShade
    /** A quiet fill over the ground, or over a picture: buttons at rest, chips, rows. */
    fun fill(alpha: Float): Color = filled(if (p.strong && alpha < 0.3f) alpha * 1.6f else alpha)
    private fun filled(alpha: Float): Color = if (p.busy && !Look.stage) androidx.compose.ui.graphics.lerp(p.ground, p.ink, alpha).copy(alpha = 0.86f) else p.ink.copy(alpha = alpha)
    fun artFill(alpha: Float): Color = p.onArt.copy(alpha = alpha)
    /** The aurora's own colours: the green of its near curtain, the violet of the far one, and the ice between. */
    val aurora = Color(0xFF52E8B4)
    val auroraIce = Color(0xFF45C8F2)
    val auroraFar = Color(0xFF9B7BFF)
    /** [accent] as a line that runs to its neighbour: progress bars and the player's track. */
    val accentLine: androidx.compose.ui.graphics.Brush get() =
        if (p.spec.line != null) androidx.compose.ui.graphics.SolidColor(progress) else if (p.accent == p.accentTo) androidx.compose.ui.graphics.SolidColor(accent) else androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(p.accent, p.accentTo))
    /** How far a film has got, on its card. */
    val progress: Color get() = p.spec.line?.let { Color(it) } ?: Color.White
    /** Errors and warnings keep red, whatever the accent. */
    val alert = Color(0xFFFF6B5E)
    /** What you stand on. Over a film it is white in every look: the one colour there is the film's own, on its line. */
    val focus: Color get() = if (Look.film) Color.White else p.focus
    val onFocus: Color get() = if (Look.film) OVER_WHITE else p.onFocus
    private val OVER_WHITE = Color(0xFF101114)
    val onFocusDim: Color get() = onFocus.copy(alpha = if (p.strong) 0.92f else 0.68f)
    val good = Color(0xFF46C96E)
    val fair = Color(0xFFF0B43C)
    val poor = Color(0xFFE5574B)

    // Layout: TV safe area is 5% of each edge. Content starts right of the collapsed rail.
    val safeX = 48.dp
    val safeTop = 27.dp
    val safeBottom = 27.dp
    val railW = 64.dp
    val contentX = 84.dp
    /** The left edge of a title page, which has no side bar. */
    val titleX = 84.dp

    // Cards: five and a half landscape tiles per row at rest, the density people asked for.
    val cardW get() = Look.now.spec.wide.dp
    /** 16:9, or the wide frame of the cinema in the look that shows its pictures so. */
    val cardRatio get() = if (Look.now.spec.scope) SCOPE else 16f / 9f
    val cardH get() = (Look.now.spec.wide / cardRatio).toInt().dp
    const val SCOPE = 2.35f
    val posterW get() = Look.now.spec.poster.dp
    /** How far a word or a line on a card keeps from the card's edge: further where the look sweeps the corners round. */
    val cardInset get() = when (Look.now.spec.cut) { app.aurora.silo.look.Cut.Round -> 8.dp; app.aurora.silo.look.Cut.Scallop -> 12.dp; else -> 16.dp }
    /** The same from its top and its foot. */
    val cardRise get() = when (Look.now.spec.cut) { app.aurora.silo.look.Cut.Round, app.aurora.silo.look.Cut.Scallop -> 8.dp; else -> 12.dp }
    val posterH get() = posterW * 1.5f // 2:3
    val cardGap = 16.dp
    // Three corners and the pill: small marks and thumbnails, cards and rows, panels.
    val rSmall get() = Look.now.corner * 0.5f
    val rCard get() = Look.now.corner
    val rPanel get() = (Look.now.corner * 1.75f).coerceAtMost(32.dp)
    val cardRadius get() = rCard
    /** The outline of a button, a chip and a small label: round ends, or the look's own small corner. */
    val pill: androidx.compose.ui.graphics.Shape get() = Look.now.control?.let { androidx.compose.foundation.shape.RoundedCornerShape(it.dp) } ?: androidx.compose.foundation.shape.CircleShape
    val focusScale = 1.06f
    /** Twice as thick with stronger contrast: where you stand shows from the far end of the room. */
    val focusRing get() = if (Look.now.strong) 4.dp else 2.dp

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

    /**
     * Springs, for anything a person moves: they start at once, carry the speed they already had when the
     * next key press redirects them, and settle. [brisk] for focus, [soft] for panels and pages.
     */
    fun <T> brisk(): androidx.compose.animation.core.FiniteAnimationSpec<T> = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(0.72f, 520f)
    fun <T> soft(): androidx.compose.animation.core.FiniteAnimationSpec<T> = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(0.9f, 240f)

    /** [ms], or nothing when motion is reduced. */
    fun ms(ms: Int) = if (reduced) 0 else ms
}

/** The app's own letters, cut from Mona Sans: one width for reading and a narrow one for names. */
val Letters = FontFamily(
    Font(R.font.aurora_regular, FontWeight.Normal),
    Font(R.font.aurora_medium, FontWeight.Medium),
    Font(R.font.aurora_semibold, FontWeight.SemiBold),
    Font(R.font.aurora_bold, FontWeight.Bold),
)

/** Round and friendly: Kids mode's own face. */
val Rounded = FontFamily(Font(R.font.fredoka_medium, FontWeight.Medium), Font(R.font.fredoka_semibold, FontWeight.SemiBold))

/** The faces of two looks: a serif for Picture House, a wide one for Noir. */
val Serif = FontFamily(Font(R.font.demo_dm_serif_display, FontWeight.Bold))
val Wide = FontFamily(Font(R.font.demo_syne, FontWeight.Bold))

/** The narrow cut: names of pages and places, countdowns and big numbers. */
val Marquee = FontFamily(Font(R.font.aurora_narrow, FontWeight.Bold))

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
    fun take(mood: Color) { color = bright(mood); lit = true }

    /** The light a picture's mood colour gives: clear enough for a line or a ring on the dark. */
    fun bright(mood: Color): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (mood.red * 255).toInt(), (mood.green * 255).toInt(), (mood.blue * 255).toInt()), hsv)
        hsv[1] = hsv[1].coerceIn(0.4f, 0.8f); hsv[2] = 0.96f
        return Color(android.graphics.Color.HSVToColor(hsv))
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
        in 18..22 -> "Good evening"
        else -> "Still up"
    }
}

/**
 * The type scale: six sizes, each at least a sixth larger than the one before, so a page never
 * holds two that nearly match. Weight, width and colour carry the rest. Nothing a person reads
 * is under 14, which is 28 pixels on a 1080p screen. One number may stand at 150: a year, or a
 * countdown seen from the doorway. TypeScaleTest holds every screen to this.
 */
object Type {
    val SIZES = listOf(14, 16, 20, 28, 40, 84)
    const val NUMBER = 150
    private val EVEN = androidx.compose.ui.text.style.LineBreak.Heading

    /** The styles of one look, built once. */
    class Styles(p: Palette) {
        // A serif's own box is lower than the app's letters: its lines keep the full line height, or they crowd each other.
        private val base = TextStyle(fontFamily = p.reading, color = p.ink, letterSpacing = 0.sp,
            lineHeightStyle = if (p.spec.reading == app.aurora.silo.look.Face.Book) androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None) else null)
        // Figures as tall as capitals: Noir's face would hang its 3, 4 and 5 under the line.
        private val name = TextStyle(fontFeatureSettings = "lnum", fontFamily = p.names, fontWeight = FontWeight.Bold, color = p.ink, letterSpacing = 0.sp,
            fontStyle = if (p.spec.slant) androidx.compose.ui.text.font.FontStyle.Italic else null)
        val display = name.copy(fontSize = 40.sp, lineHeight = 42.sp)
        val headline = base.copy(fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
        val title = base.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
        // Stories break evenly, so none ends on a line with one word.
        val body = base.copy(lineBreak = EVEN, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Normal, color = p.inkDim)
        val meta = base.copy(lineBreak = EVEN, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, color = p.inkDim)
        val label = base.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
        val heading = title.copy(fontFeatureSettings = "lnum", fontFamily = p.headings, fontSize = p.spec.headingSize.sp, letterSpacing = (p.spec.headingSize * p.spec.headingAir).sp,
            // The wide face stands a little closer over a row, so its names are as tall as any look's and no longer.
            textGeometricTransform = if (p.spec.headings == app.aurora.silo.look.Face.Wide) androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 0.86f) else null)
        val caption = base.copy(lineBreak = EVEN, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = p.muted)
        val marquee = name.copy(fontSize = 40.sp, lineHeight = 41.sp)
    }

    private val now get() = Look.now.styles
    val display get() = now.display
    val headline get() = now.headline
    /** Keypads and Simple mode's larger words. */
    val lead get() = now.title
    val title get() = now.title
    val body get() = now.body
    val meta get() = now.meta
    val label get() = now.label
    /** The name above a row. */
    val heading get() = now.heading
    val caption get() = now.caption
    /** The names' face. Set the size where it is used. */
    val marquee get() = now.marquee
    /** Page headings. */
    val page get() = now.display

    /** For text over artwork: a soft shadow keeps it legible on bright frames. */
    val overArt: Shadow get() = if (Look.now.strong) Shadow(Color(0xE6000000), blurRadius = 14f) else Shadow(Color(0x99000000), blurRadius = 8f)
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
    /** A colour on its way to another one, in place of [color]: read only as the words are drawn. */
    ink: androidx.compose.runtime.State<Color>? = null,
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
                // Dark words on paper throw no shadow. Light ones over a picture do.
                shadow = if (shadow && !(Look.now.spec.light && (color == Color.Unspecified || color == G.ink || color == G.inkDim))) Type.overArt else null,
            )
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        color = ink?.let { i -> androidx.compose.ui.graphics.ColorProducer { i.value } },
    )
}
