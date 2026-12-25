package app.aurora.touch.design

import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aurora.silo.look.Face
import app.aurora.silo.look.LookSpec
import app.aurora.silo.look.Looks
import app.aurora.silo.look.Scene
import app.aurora.touch.res.Res
import app.aurora.touch.res.syne_bold
import app.aurora.touch.res.aurora_bold
import app.aurora.touch.res.aurora_medium
import app.aurora.touch.res.aurora_narrow
import app.aurora.touch.res.aurora_regular
import app.aurora.touch.res.aurora_semibold
import app.aurora.touch.res.book_medium
import app.aurora.touch.res.book_regular
import app.aurora.touch.res.book_semibold
import app.aurora.touch.res.demo_abril_fatface
import app.aurora.touch.res.demo_archivo_black
import app.aurora.touch.res.demo_bebas_neue
import app.aurora.touch.res.demo_cinzel
import app.aurora.touch.res.demo_dm_serif_display
import app.aurora.touch.res.demo_fraunces
import app.aurora.touch.res.demo_oswald
import app.aurora.touch.res.demo_space_grotesk
import app.aurora.touch.res.demo_syne
import app.aurora.touch.res.fredoka_medium
import app.aurora.touch.res.fredoka_semibold
import app.aurora.touch.res.grid_medium
import app.aurora.touch.res.grid_regular
import app.aurora.touch.res.grid_semibold
import org.jetbrains.compose.resources.Font
import kotlin.math.abs
import kotlin.math.floor

/*
 * The app's design system, sized for a hand. Colours, corners and letters come from the look in
 * use (app.aurora.silo.look, the same table the TV reads), so a new look is one table and no screen.
 */

/** Where a palette is worn: on a page, on a film's own page, or on top of a picture. */
enum class Worn { Page, Stage, Art }

/** One look, ready to draw with. [worn] says on what. */
class Palette(val spec: LookSpec, val worn: Worn = Worn.Page) {
    val id get() = spec.id
    /** Classic has no scene: true black, larger pictures and closer letters are its own idea. */
    val bare: Boolean = spec.id == "classic"
    /** A look that melts no picture into the page: on paper a film is a plate, in Classic a cinema's frame. */
    val framed: Boolean get() = light || bare
    /** Classic's black is the warm one of a dark house, not the cold one of a set that is off. */
    val ground = if (bare) Color(0xFF090605) else Color(if (worn == Worn.Art) spec.artShade else spec.ground)
    /** How much larger this look draws the pictures of its rows. */
    val grown: Float = if (bare) 1.2f else 1f
    val surface = Color(spec.surface)
    val surfaceHi = Color(spec.surfaceHi)
    /** Sheets, panels and notices. */
    val panel = Color(spec.panel)
    val ink = Color(if (worn == Worn.Art) spec.onArt else spec.ink)
    /** Neon's small print is nearer to white than its table says: thin lilac letters on violet are soft in the hand. */
    val inkDim = if (worn == Worn.Art) ink.copy(alpha = 0.82f) else if (spec.id == "neon") lerp(Color(spec.inkDim), Color(spec.ink), 0.40f) else Color(spec.inkDim)
    val muted = if (worn == Worn.Art) ink.copy(alpha = 0.7f) else if (spec.light && worn == Worn.Page) lerp(Color(spec.muted), Color(spec.ink), 0.10f) else if (spec.id == "house") lerp(Color(spec.muted), Color(spec.ink), 0.24f) else if (spec.id == "neon") lerp(Color(spec.muted), Color(spec.ink), 0.36f) else Color(spec.muted)
    val accent = Color(spec.accent)
    /** Ink for text and icons that sit on [accent]. */
    val onAccent = Color(spec.onAccent)
    /** The one filled button of a page, and what is chosen by it. */
    /** Neon has one accent, its pink; the blue of its other tube is only ever a line. */
    val neon: Boolean = spec.id == "neon"
    /** Classic's one red: its main button, the place you are in and how far a film has got. A shade deeper under white words. */
    val red = Color(spec.line ?: spec.accent)
    val main = if (spec.id == "classic") lerp(red, Color.Black, 0.10f) else Color(if (neon) spec.accent else spec.focus)
    val onMain = if (spec.id == "classic") Color.White else Color(if (neon) spec.onAccent else spec.onFocus)
    /** Words and shade over a picture. A picture is always lit from behind, so a light look keeps these light. */
    val onArt = Color(spec.onArt)
    val onArtDim = onArt.copy(alpha = 0.82f)
    val artShade = Color(spec.artShade)
    val light: Boolean get() = spec.light && worn == Worn.Page
    val scene: Scene get() = if (worn == Worn.Art) Scene.Plain else spec.scene
    /** A lively scene stands behind the page: quiet fills are then plates of colour, not glass. */
    val busy: Boolean = scene !in setOf(Scene.Plain, Scene.Aurora, Scene.Paper, Scene.Blinds)
    /** Every picture is grey until a finger is on it: on a film's own page too, for a rule with holes is none. */
    val mono: Boolean get() = spec.mono
    val round: Boolean get() = spec.reading == Face.Round
    /** One colour per row, in turn: the marks beside the names of a child's rows. */
    val marks = spec.marks.map { Color(it) }.ifEmpty { listOf(accent) }

    /** Words on a plate of [c]: dark on a bright one, light on a deep one. */
    fun on(c: Color): Color = if (0.299f * c.red + 0.587f * c.green + 0.114f * c.blue > 0.56f) Color(0xFF14102E) else Color.White

    /** Figures on a small full field of [c]: near black or white, whichever is read better. One of the two always passes 4.5 to 1. */
    fun figure(c: Color): Color = if (contrast(c, Color(0xFF101012)) >= contrast(c, Color.White)) Color(0xFF101012) else Color.White

    val line = ink.copy(alpha = 0.18f)
    /** On paper a quiet fill is a warm stone, a little darker than the page: ink laid over cream turns grey and cold. */
    private val stone = lerp(surfaceHi, Color(spec.accentTo), 0.22f)
    /** A quiet fill over the ground or a picture: buttons at rest, chips, rows. */
    fun fill(alpha: Float): Color = if (light) (if (alpha <= 0.08f) surface else lerp(surfaceHi, stone, ((alpha - 0.1f) * 4f).coerceIn(0f, 1f))).copy(alpha = 0.96f) else if (busy) lerp(ground, ink, alpha).copy(alpha = 0.88f) else ink.copy(alpha = alpha)
    /** What every button that is not the main one is made of, [on] when it is the chosen one. Neon's is clear violet glass with a lit edge: grey laid over violet turns to mud. */
    fun quiet(on: Boolean = false): Color = if (neon) NEON_GLASS.copy(alpha = if (on) 0.62f else 0.36f) else fill(if (on) 0.32f else 0.14f)
    /** The thin lit edge of that glass; on paper a fine line in ink, for stone barely shows on cream. */
    val quietEdge: Brush? = if (neon) Brush.verticalGradient(listOf(Color(0xFFCDB8FF).copy(alpha = 0.72f), Color(0xFF9B7BFF).copy(alpha = 0.30f))) else if (light) SolidColor(ink.copy(alpha = 0.20f)) else null
    /** The ground of the row or the place that is chosen: an ember on paper, a light glass elsewhere. */
    val chosen: Color = if (light) lerp(surface, accent, 0.17f) else fill(0.18f)
    /** What floats over a page and lets it through: the bar, round buttons. */
    val veil = lerp(ground, surfaceHi, if (light) 0f else 0.35f).copy(alpha = if (light) 0.95f else 0.66f)
    /** Where you are. Classic says it with its one red line. */
    val accentLine: Brush = if (bare) SolidColor(red) else if (spec.accent == spec.accentTo) SolidColor(accent) else Brush.horizontalGradient(listOf(accent, Color(spec.accentTo)))
    val frame: Brush? = spec.frameLine.takeIf { it.size > 1 }?.let { l -> Brush.linearGradient(l.map { Color(it) }) }

    /**
     * [c] as this look shows it: grey where pictures are, and in Classic, which keeps its one red for what is
     * going on now. A look of few colours answers with the nearest of its own: wine, brass and bottle green in
     * the Picture House, pink, violet and cyan in Neon. How bright it was, it stays.
     */
    fun tone(c: Color): Color {
        val l = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue
        if (mono || bare) return Color(l, l, l, c.alpha)
        val own = range ?: return c
        val (h, s, v) = c.hsv()
        val near = if (s < 0.08f) own.first() else own.minBy { o -> abs((h - o.first + 540f).mod(360f) - 180f) }
        return hsvColor(near.first, near.second, (0.24f + v * 0.52f).coerceAtMost(near.third)).copy(alpha = c.alpha)
    }

    /** A tint for one of many kinds, so that neighbours differ: in a look of few colours each kind takes one of them, clear or deep. */
    fun kind(c: Color): Color {
        val own = range ?: return tone(c)
        // Picture House has four clean colours for its doors and genres: oxblood, brass, bottle green and plum, the first and third in two depths. None is a mix of two.
        if (spec.id == "house") return houseKind(c.hsv().first)
        val slot = c.hsv().first.let { h -> when { h < 25f || h >= 340f -> 0; h < 90f -> 1; h < 160f -> 2; h < 205f -> 3; h < 260f -> 4; else -> 5 } }
        val (h, s, v) = own[slot % own.size]
        return hsvColor(if (slot >= own.size) (h + 16f) % 360f else h, s, if (slot >= own.size) v * 0.72f else (v * 1.25f).coerceAtMost(0.9f))
    }

    /** The air between a name and the note under it: letters with long tails need more of it. */
    val leading: Dp get() = if (spec.id == "house") 8.dp else 2.dp

    /** True in a look that holds every tint to a few colours of its own. */
    val ranged: Boolean get() = range != null

    /** The few colours of a look that has few: hue, strength and how bright each may get. */
    private val range: List<Triple<Float, Float, Float>>? get() = when (spec.id) {
        "house" -> listOf(Triple(348f, 0.68f, 0.56f), Triple(36f, 0.62f, 0.66f), Triple(158f, 0.60f, 0.42f), Triple(308f, 0.44f, 0.46f))
        "neon" -> listOf(Triple(328f, 0.72f, 0.80f), Triple(262f, 0.60f, 0.78f), Triple(192f, 0.74f, 0.66f))
        else -> null
    }

    /** Three tints and what they mean: what is yours, what is on tonight, what looks back. The same on every page that sorts by them. */
    val tints: List<Color> = when {
        marks.size > 1 -> marks.take(3)
        bare -> listOf(Color(0xFFD6D6D6), Color(0xFFB2B2B2), Color(0xFF8E8E8E))
        neon -> listOf(accent, Color(0xFF9B7BFF), Color(spec.accentTo))
        spec.id == "house" -> listOf(accent, Color(0xFFC2475C), Color(0xFF5FA98A))
        spec.scene == Scene.Aurora -> listOf(Lights.green, Lights.ice, Lights.far)
        else -> listOf(accent, lerp(accent, ink, 0.45f), lerp(accent, surfaceHi, 0.45f))
    }

    /** A tint as letters on the ground: lifted on a dark look, deepened on a light one, so it reads on both. */
    fun lit(tint: Color): Color = if (light) lerp(tint, Color.Black, 0.5f) else if (range != null) lerp(tint, Color.White, 0.3f) else lerp(tone(tint), Color.White, 0.42f)
    /** A card's ground with [share] of [tint] in it. */
    fun wash(tint: Color, share: Float): Color = lerp(surface, tone(tint), if (light) share * 0.6f else share)

    /** Errors keep red. The marks of a score are green, amber and red, dark enough to read on paper, and three greys in a look without colour. */
    val alert = if (mono) Color(0xFFF2F2F2) else if (light) Color(0xFFB3261E) else Color(0xFFFF7A6E)
    /** The dot that says something is new. Classic's red is for Play and for how far a film has got, so there it is white. */
    val note = if (bare) Color(0xFFF2F2F2) else alert
    val good = if (mono) Color(0xFFE6E6E6) else if (light) Color(0xFF1E7A3C) else Color(0xFF46C96E)
    val fair = if (mono) Color(0xFFB4B4B4) else if (light) Color(0xFF8A5A00) else Color(0xFFF0B43C)
    val poor = if (mono) Color(0xFF8C8C8C) else if (light) Color(0xFFB3261E) else Color(0xFFFF7A6E)

    // Three corners and the pill: small marks and thumbnails, cards and rows, sheets and panels.
    val rSmall: Dp = (spec.corner * 0.5f).dp
    val rCard: Dp = spec.corner.dp
    val rPanel: Dp = (spec.corner * 1.75f).coerceAtMost(32f).dp

    /** A button's ends: round, or cut square in a look whose corners are. */
    /** A look with square corners has them everywhere: bar, buttons and marks. */
    val sharp: Boolean = spec.corner < 4
    val pill: androidx.compose.ui.graphics.Shape = if (sharp) androidx.compose.foundation.shape.RoundedCornerShape(spec.corner.dp) else androidx.compose.foundation.shape.CircleShape
    /** The light round what is chosen or about to play: the look's own, or the colour of the artwork. */
    val halo = if (neon) accent else Color(spec.halo)
    fun haloOf(art: Color): Color = if (spec.haloOwn) halo else tone(art)

    // Layout for a hand: a 16 dp gutter and cards a thumb can hit.
    val gutter = 16.dp
    val cardGap = 12.dp
}

private val NEON_GLASS = Color(0xFF7B4DFF)

/** The aurora's own colours: the green of its near curtain, the ice between, the violet of the far one. */
object Lights {
    val green = Color(0xFF52E8B4)
    val ice = Color(0xFF45C8F2)
    val far = Color(0xFF9B7BFF)
}

val LocalPalette = staticCompositionLocalOf { Look.of(Looks.aurora) }

/** The palette in force where this is read: a page wears the look, a film's page its dark twin, words on a picture the light one. */
val G: Palette
    @Composable @ReadOnlyComposable get() = LocalPalette.current

/**
 * Outer Space in the hand: black and teal, where the look's own table is a blue that lies near the violet of Bedtime. The words,
 * the coral of its rocket and the mint of its button stay; only grounds, quiet words and the marks of its rows change.
 */
private val deepSpace = Looks.space.run {
    LookSpec(
        id, name, note, ground = 0xFF03080A, surface = 0xFF0C2A2E, surfaceHi = 0xFF17434A, panel = 0xFA071A1D,
        ink = ink, inkDim = 0xFFCFEBEA, muted = 0xFF95BDBE, accent = accent, onAccent = onAccent, focus = focus, onFocus = onFocus,
        corner = corner, reading = reading, names = names, scene = scene, haloOwn = haloOwn, cut = cut, sway = sway,
        marks = listOf(0xFF6CF0C2, 0xFFFF9A78, 0xFFFFD166, 0xFF4FE0E6, 0xFFB8F5EC, 0xFFFFE9C9),
    )
}

/**
 * The look in use. A grown-up's profile wears one of [Looks.adults], Kids mode one of
 * [Looks.children]. A film's own page and the player wear [stage]: a bright look lowers its lights there.
 */
object Look {
    private val made = HashMap<Pair<String, Worn>, Palette>()
    fun of(spec: LookSpec, worn: Worn = Worn.Page): Palette = made.getOrPut(spec.id to worn) { Palette(if (spec.id == Looks.space.id) deepSpace else spec, worn) }

    private var chosen by mutableStateOf(Looks.aurora)
    /** The child's look while Kids mode is on, else nothing. */
    private var child by mutableStateOf<LookSpec?>(null)
    private val spec get() = child ?: chosen

    val now: Palette get() = of(spec)
    val stage: Palette get() = of(Looks.onStage(spec), Worn.Stage)
    /** The profile's own look, by name. An unknown name falls back to Aurora. */
    var id: String
        get() = chosen.id
        set(v) { chosen = Looks.adult(v) }
    /** The child's look by name, or null to wear the grown-ups' one. */
    fun child(id: String?) { child = id?.let(Looks::child) }
}

/** Everything inside wears [p]: colours, letters, and Material's own parts. */
@Composable
fun Wear(p: Palette, content: @Composable () -> Unit) {
    val faces = LocalFaces.current ?: error("The faces are loaded by DesignRoot")
    val roomy = LocalRoomy.current
    val type = remember(p, faces, roomy) { TypeSet(faces, p, roomy) }
    val scheme = remember(p) {
        val base = if (p.light) lightColorScheme() else darkColorScheme()
        base.copy(
            primary = p.accent, onPrimary = p.onAccent, secondary = p.accent, onSecondary = p.onAccent, background = p.ground, onBackground = p.ink,
            surface = p.surface, onSurface = p.ink, surfaceVariant = p.surfaceHi, onSurfaceVariant = p.inkDim,
            surfaceContainer = p.surface, surfaceContainerHigh = p.surfaceHi, surfaceContainerHighest = p.surfaceHi, outline = p.line, error = p.alert,
        )
    }
    val words = remember(p, faces) {
        val f = faces.of(p.spec.reading); val m = androidx.compose.material3.Typography()
        m.copy(bodyLarge = m.bodyLarge.copy(fontFamily = f), bodyMedium = m.bodyMedium.copy(fontFamily = f), bodySmall = m.bodySmall.copy(fontFamily = f), labelLarge = m.labelLarge.copy(fontFamily = f), headlineSmall = type.lead)
    }
    // Text and icons drawn straight on the page take the ink: Compose's own default is black.
    MaterialTheme(colorScheme = scheme, typography = words) { CompositionLocalProvider(LocalPalette provides p, LocalType provides type, LocalContentColor provides p.ink, content = content) }
}

/** Words and marks on a picture: light ink whatever the look. */
@Composable
fun OnArt(content: @Composable () -> Unit) { val p = G; Wear(remember(p.spec.id) { Look.of(p.spec, Worn.Art) }, content) }

/** A film's own page, the big picture on Home, and games: the room goes dark. */
@Composable
fun OnStage(content: @Composable () -> Unit) { val p = G; Wear(remember(p.spec.id) { Look.of(Looks.onStage(p.spec), Worn.Stage) }, content) }

/** The faces, loaded once at the root. */
class Faces(val letters: FontFamily, val narrow: FontFamily, val round: FontFamily, val serif: FontFamily, val wide: FontFamily, val book: FontFamily, val grid: FontFamily, val syne: FontFamily, val demo: List<FontFamily> = emptyList()) {
    fun of(f: Face): FontFamily = when (f) { Face.Letters -> letters; Face.Narrow -> narrow; Face.Serif -> serif; Face.Wide -> wide; Face.Round -> round; Face.Book -> book; Face.Grid -> grid }
}

val LocalFaces = staticCompositionLocalOf<Faces?> { null }

/** True on a tablet: its page is read from further off, so headings and names stand one step larger. */
val LocalRoomy = staticCompositionLocalOf { false }

/**
 * The type scale: six sizes, each at least a sixth larger than the one before, so a page never
 * holds two that nearly match. Weight, width and colour carry the rest. A tablet has six of its
 * own, every one of them a step up: it is read from further off, so nothing on it is under 16. DesignRulesTest holds every screen to it.
 */
object Scale {
    val SIZES = listOf(14, 16, 20, 28, 40, 84)
    val ROOMY = listOf(16, 19, 24, 40, 56, 84)
    /** The next size down, for a face that sets wide. */
    fun under(size: TextUnit): TextUnit = (SIZES.lastOrNull { it < size.value } ?: SIZES.first()).sp
}

/** Figures as tall as capitals: the wide face sets old ones otherwise, and "Top 10" reads "Top 1o". */
private const val LINING = "lnum"

/** The styles of one look. */
class TypeSet(f: Faces, p: Palette, roomy: Boolean = false, inSheet: Boolean = false) {
    // A serif of thin strokes and long tails needs more air between its lines than the others do. Its small print does not: there the air belongs over and under the note ([Palette.leading]).
    private val air = if (p.spec.id == "house") 2 else 0
    private val base = TextStyle(fontFamily = f.of(p.spec.reading), color = p.ink, letterSpacing = 0.sp, fontFeatureSettings = if (p.spec.names == Face.Wide) LINING else null)
    // Each display face has one cut. Asking for it by its own weight keeps a system from thickening it.
    // The wide face is for a word or two set large ([wide]). Everything longer wears the narrower cut of the same family.
    private val broad = p.spec.names == Face.Wide
    private val cut = if (broad) f.syne else f.of(p.spec.names)
    private val name = TextStyle(fontFamily = cut, fontWeight = if (p.round) FontWeight.SemiBold else FontWeight.Bold, color = p.ink, lineBreak = LineBreak.Heading, letterSpacing = if (p.bare) (-0.035).em else 0.sp, fontFeatureSettings = if (broad) LINING else null, fontStyle = if (p.spec.slant) FontStyle.Italic else null,
        // A name in neon is a tube of light: it glows on the wall behind it.
        shadow = if (p.neon) androidx.compose.ui.graphics.Shadow(p.accent.copy(alpha = 0.75f), Offset.Zero, 22f) else null)
    /** The same without the glow: under 28 sp it fills the letters' own openings and blurs them. */
    private val plain = name.copy(shadow = null)
    /** A number that fills the page: a year, a countdown. */
    val number = name.copy(fontSize = 84.sp, lineHeight = 84.sp)
    /** The name of a place, and big words. */
    val display = when { roomy -> name.copy(fontSize = 56.sp, lineHeight = if (broad) 62.sp else 58.sp); broad -> name.copy(fontSize = 40.sp, lineHeight = 46.sp); else -> name.copy(fontSize = 40.sp, lineHeight = 42.sp) }
    /** The name of a place in one short word: a look with a wide face sets it in that one. */
    /** One cut for every page, short name or long: two widths of one face read as two faces. */
    fun called(@Suppress("UNUSED_PARAMETER") place: String): TextStyle = display
    /** The name of a page that another led to, and of a tile. */
    val page = if (roomy) name.copy(fontSize = 40.sp, lineHeight = if (broad) 46.sp else 44.sp) else name.copy(fontSize = 28.sp, lineHeight = if (broad) 34.sp else 32.sp)
    val tile = if (roomy) plain.copy(fontSize = 24.sp, lineHeight = if (broad) 29.sp else 26.sp) else plain.copy(fontSize = 20.sp, lineHeight = if (broad) 25.sp else 22.sp)
    /** The page's own name in its bar once the page has moved: its own face, small. */
    val bar = plain.copy(fontSize = if (roomy) 24.sp else 20.sp, lineHeight = if (roomy) 30.sp else 26.sp)
    val headline = base.copy(fontSize = if (roomy) 24.sp else 28.sp, lineHeight = if (roomy) 30.sp else 33.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)
    /** What names a sheet or a list wears the face of the page names, whatever it was opened from. */
    val sheet = if (roomy) plain.copy(fontSize = 24.sp, lineHeight = if (broad) 30.sp else 28.sp) else plain.copy(fontSize = 20.sp, lineHeight = if (broad) 26.sp else 24.sp)
    /** The name above a row. In a sheet it is the sheet's own name. */
    val lead = if (inSheet) sheet else base.copy(fontSize = if (roomy) 24.sp else 20.sp, lineHeight = if (roomy) 30.sp else 25.sp, fontWeight = if (p.bare || broad) FontWeight.Bold else FontWeight.SemiBold, fontFamily = if (p.spec.headings == Face.Wide) f.syne else f.of(p.spec.headings), letterSpacing = if (p.bare) (-0.02).em else 0.sp)
    val title = base.copy(fontSize = if (roomy) 19.sp else 16.sp, lineHeight = ((if (roomy) 25 else 21) + air).sp, fontWeight = FontWeight.SemiBold)
    val body = base.copy(fontSize = if (roomy) 19.sp else 16.sp, lineHeight = ((if (roomy) 27 else 23) + air).sp, fontWeight = FontWeight.Normal, color = p.inkDim)
    /** A few lines that stand for themselves, a story cut short or what an empty page says: all about as long, so that no word is left alone on the last. */
    val story = body.copy(lineBreak = LineBreak.Heading)
    val fact = base.copy(fontSize = if (roomy) 19.sp else 16.sp, lineHeight = if (roomy) 25.sp else 21.sp, fontWeight = FontWeight.Medium, color = p.inkDim)
    val label = base.copy(fontSize = if (roomy) 16.sp else 14.sp, lineHeight = ((if (roomy) 21 else 18) + air).sp, fontWeight = FontWeight.SemiBold)
    val meta = base.copy(fontSize = if (roomy) 16.sp else 14.sp, lineHeight = (if (roomy) 22 else 19).sp, fontWeight = FontWeight.Medium, color = p.inkDim)
    val caption = base.copy(fontSize = if (roomy) 16.sp else 14.sp, lineHeight = (if (roomy) 21 else 18).sp, fontWeight = FontWeight.Medium, lineBreak = LineBreak.Heading, color = p.muted)
}

val LocalType = staticCompositionLocalOf<TypeSet?> { null }

/** Everything inside is a sheet: its name is set as the pages' names are. */
@Composable
fun SheetWords(content: @Composable () -> Unit) {
    val faces = LocalFaces.current ?: error("The faces are loaded by DesignRoot"); val roomy = LocalRoomy.current; val p = G
    CompositionLocalProvider(LocalType provides remember(p, faces, roomy) { TypeSet(faces, p, roomy, inSheet = true) }, content = content)
}

/** The type scale in use. */
val Type: TypeSet
    @Composable @ReadOnlyComposable get() = LocalType.current ?: error("Type is set by DesignRoot")

/** Loads the faces and dresses the app in the look in use. */
@Composable
fun DesignRoot(stage: Boolean = false, content: @Composable () -> Unit) {
    val letters = FontFamily(
        Font(Res.font.aurora_regular, FontWeight.Normal), Font(Res.font.aurora_medium, FontWeight.Medium),
        Font(Res.font.aurora_semibold, FontWeight.SemiBold), Font(Res.font.aurora_bold, FontWeight.Bold),
    )
    val narrow = FontFamily(Font(Res.font.aurora_narrow, FontWeight.Bold))
    val round = FontFamily(Font(Res.font.fredoka_medium, FontWeight.Medium), Font(Res.font.fredoka_semibold, FontWeight.SemiBold))
    val serif = FontFamily(Font(Res.font.demo_dm_serif_display, FontWeight.Bold))
    val wide = FontFamily(Font(Res.font.demo_syne, FontWeight.Bold))
    val syne = FontFamily(Font(Res.font.syne_bold, FontWeight.Bold))
    val book = FontFamily(Font(Res.font.book_regular, FontWeight.Normal), Font(Res.font.book_medium, FontWeight.Medium), Font(Res.font.book_semibold, FontWeight.SemiBold))
    val grid = FontFamily(Font(Res.font.grid_regular, FontWeight.Normal), Font(Res.font.grid_medium, FontWeight.Medium), Font(Res.font.grid_semibold, FontWeight.SemiBold))
    // The demo library's title faces, in the TV's order.
    val demo = listOf(
        Res.font.demo_bebas_neue, Res.font.demo_cinzel, Res.font.demo_abril_fatface, Res.font.demo_archivo_black,
        Res.font.demo_dm_serif_display, Res.font.demo_oswald, Res.font.demo_space_grotesk, Res.font.demo_fraunces, Res.font.demo_syne,
    ).map { FontFamily(Font(it)) }
    val faces = remember(letters, narrow, round, serif, wide, book, grid, syne, demo) { Faces(letters, narrow, round, serif, wide, book, grid, syne, demo) }
    val roomy = with(androidx.compose.ui.platform.LocalWindowInfo.current.containerSize) { minOf(width, height) } / androidx.compose.ui.platform.LocalDensity.current.density >= 600f
    CompositionLocalProvider(LocalFaces provides faces, LocalRoomy provides roomy) { Wear(if (stage) Look.stage else Look.now, content) }
}

/** A printer's apostrophe between letters: "Can’t", not "Can't". */
fun curled(s: String): String = if ('\'' in s) s.replace(STRAIGHT, "’") else s

private val STRAIGHT = Regex("(?<=\\p{L})'(?=\\p{L})|(?<=s)'(?= )")

/** Where [text], cut by the page at [end], ends on a whole word. Null when it has no second word to spare. */
internal fun wholeWords(text: String, end: Int): String? {
    if (end <= 0 || end >= text.length) return null
    var i = if (text[end].isWhitespace()) end else text.lastIndexOf(' ', end - 1)
    if (i <= 0) return null
    // "The Lion and the…" reads better without the words that lead nowhere, and without a comma or a dot.
    fun trim() { while (i > 0 && !text[i - 1].isLetterOrDigit() && text[i - 1] !in ")]”’%") i-- }
    trim()
    repeat(4) {
        val from = text.lastIndexOf(' ', (i - 1).coerceAtLeast(0)) + 1
        if (from <= 0 || text.substring(from, i).lowercase() !in LEADS_ON) return@repeat
        i = from; trim()
    }
    return if (i <= 0) null else text.substring(0, i) + "…"
}

/** Words a cut line must not end on. */
private val LEADS_ON = setOf("a", "an", "the", "and", "or", "but", "of", "in", "on", "at", "to", "for", "with", "by", "from", "as", "when", "while", "that", "who", "his", "her", "their", "its", "is", "&")

/** Text in the design system's style. What does not fit ends after a whole word; a screen reader still gets all of it. */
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
    minLines: Int = 1,
) {
    // Dark words on paper throw no shadow. Light ones over a picture do.
    val soft = shadow && !G.light
    val full = curled(text)
    var cut by remember(full, style, size, maxLines) { mutableStateOf<Pair<String, Int>?>(null) }
    BasicText(
        text = cut?.first ?: full,
        modifier = if (cut == null) modifier else modifier.semantics { this.text = androidx.compose.ui.text.AnnotatedString(full) },
        onTextLayout = if (maxLines == Int.MAX_VALUE) null else ({ r ->
            val room = r.layoutInput.constraints.maxWidth
            val was = cut
            if (was != null) { if (room > was.second) cut = null }
            else if (r.hasVisualOverflow && r.lineCount > 0) wholeWords(full, r.getLineEnd(r.lineCount - 1, visibleEnd = true))?.let { cut = it to room }
        }),
        style = style.merge(
            TextStyle(
                color = color,
                textAlign = align ?: TextAlign.Unspecified,
                fontSize = size,
                fontWeight = weight,
                lineHeight = if (size.isSp) size * 1.2f else TextUnit.Unspecified,
                shadow = if (soft) Shadow(Color(0x99000000), blurRadius = 8f) else null,
            ),
        ),
        minLines = minLines, maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The colour of the artwork in view, lifted to a light the sky and marks can wear, as on the TV.
 * Off, both stay the app's own.
 */
object Aura {
    var on by mutableStateOf(true)
    var color by mutableStateOf(Lights.green)
        private set
    var lit by mutableStateOf(false)
        private set

    fun take(mood: Color) {
        val (h, s, _) = mood.hsv()
        // A picture of snow or fog has no hue of its own: it lights the room like the winter it is.
        color = if (s < 0.1f) hsvColor(205f, 0.4f, 0.96f) else hsvColor(h, s.coerceIn(0.4f, 0.8f), 0.96f); lit = true
    }

    fun rest() { lit = false }

    val accent: Color @Composable get() = if (on && lit) color else G.accent
}

/** Hue in degrees, saturation and value, each 0 to 1 but the hue. */
fun Color.hsv(): Triple<Float, Float, Float> {
    val r = red; val g = green; val b = blue
    val max = maxOf(r, g, b); val min = minOf(r, g, b); val d = max - min
    val h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d).mod(6f))
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    val s = if (max == 0f) 0f else d / max
    return Triple(if (h < 0) h + 360f else h, s, max)
}

fun hsvColor(h: Float, s: Float, v: Float): Color {
    val c = v * s
    val hh = (h.mod(360f)) / 60f
    val x = c * (1 - abs(hh.mod(2f) - 1))
    val (r, g, b) = when (floor(hh).toInt()) {
        0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
    }
    val m = v - c
    return Color(r + m, g + m, b + m)
}

/** How far apart in light two colours are, as WCAG counts it: 1 the same, 21 black on white. */
fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

/** Which of Picture House's four a kind of [hue] takes. The narrow steps between 212 and 240 keep the blues of the genres, which stand side by side, apart. */
internal fun houseKind(hue: Float): Color = when {
    hue < 30f || hue >= 340f -> hsvColor(352f, 0.76f, 0.60f)
    hue < 100f -> hsvColor(38f, 0.74f, 0.74f)
    hue < 165f -> hsvColor(158f, 0.66f, 0.46f)
    hue < 212f -> hsvColor(162f, 0.70f, 0.34f)
    hue < 218f -> hsvColor(308f, 0.50f, 0.48f)
    hue < 225f -> hsvColor(38f, 0.74f, 0.74f)
    hue < 240f -> hsvColor(350f, 0.78f, 0.44f)
    else -> hsvColor(308f, 0.50f, 0.48f)
}
