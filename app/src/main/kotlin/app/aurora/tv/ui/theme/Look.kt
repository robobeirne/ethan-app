package app.aurora.tv.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aurora.tv.R
import app.aurora.silo.look.Face
import app.aurora.silo.look.LookSpec
import app.aurora.silo.look.Looks
import app.aurora.silo.look.Scene

/** One look of the whole app, ready to draw with: its colours, its letters, its corners and what it paints behind the pages. */
class Palette(val spec: LookSpec, /** Stronger contrast: quiet words come up to the full ink, and lines and rings stand out. */ val strong: Boolean = false) {
    val id get() = spec.id
    val name get() = spec.name
    val ground = Color(spec.ground)
    val surface = Color(spec.surface)
    val surfaceHi = Color(spec.surfaceHi)
    val panel = Color(spec.panel)
    val ink = Color(spec.ink)
    val inkDim = lit(Color(spec.inkDim), 10f)
    val muted = lit(Color(spec.muted), 7f)
    /** The wide screen of Classic wears its red on what you press and what is on: Noir, the other black room, stays without a colour. */
    val accent = if (spec.scope) CLASSIC_RED else Color(spec.accent)
    val onAccent = if (spec.scope) Color.White else Color(spec.onAccent)
    val accentTo = Color(spec.accentTo)
    val focus = Color(spec.focus)
    val onFocus = Color(spec.onFocus)
    val onArt = Color(spec.onArt)
    val artShade = Color(spec.artShade)
    val corner: Dp = if (spec.scope) 6.dp else spec.corner.dp
    /** The corner of a button, or none for the round ends of a pill. */
    val control: Int? = if (spec.scope) 6 else spec.control
    /** The look's own light round what you stand on, and whether it keeps that light or takes the artwork's. */
    val halo = Color(spec.halo)
    val haloOwn: Boolean = spec.haloOwn
    val reading: FontFamily = spec.reading.family
    val names: FontFamily = spec.names.family
    val headings: FontFamily = spec.headings.family
    /** A lively scene stands behind the pages: quiet fills are then plates of colour, not glass. */
    val busy: Boolean = scene !in setOf(Scene.Plain, Scene.Aurora, Scene.Paper, Scene.Blinds)
    val scene: Scene get() = spec.scene
    /** The big picture has an edge and the page goes on under it, in place of a picture that fills the screen. */
    val framed: Boolean get() = spec.bleed
    /** The big picture hangs on the page as a print, clear of every word, and the words round it stand in ink. */
    val print: Boolean = spec.bleed && spec.light && spec.cut != app.aurora.silo.look.Cut.Scallop
    val marks = spec.marks.map { Color(it) }
    /** The page is plain black: a card needs a line of its own to end on. */
    val blackPage: Boolean = spec.ground == 0xFF000000L
    val styles by lazy { Type.Styles(this) }

    /** [quiet] as it is, or with stronger contrast brought toward the ink until it stands [least] to one on every ground a page has. */
    private fun lit(quiet: Color, least: Float): Color {
        if (!strong) return quiet
        val ink = Color(spec.ink); val grounds = listOf(spec.ground, spec.surface, spec.panel).map { Color(it).copy(alpha = 1f) }
        return (0..10).map { androidx.compose.ui.graphics.lerp(quiet, ink, it / 10f) }.firstOrNull { c -> grounds.all { contrast(c, it) >= least } } ?: ink
    }
}

/** Classic's one colour: the red of a cinema's seats, deep enough for white letters on it. */
val CLASSIC_RED = Color(0xFFCF3228)

/** How far two colours stand apart, 1 to 21, as the web's accessibility rules count it. */
internal fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return if (x > y) x / y else y / x }

val Face.family: FontFamily get() = when (this) {
    Face.Letters -> Letters
    Face.Narrow -> Marquee
    Face.Serif -> Serif
    Face.Wide -> Wide
    Face.Round -> Rounded
    Face.Book -> Book
    Face.Grid -> Grid
}

/** Reading faces of two looks: a book's letters for Picture House, a sign-maker's for Neon. */
val Book = FontFamily(Font(R.font.book_regular, FontWeight.Normal), Font(R.font.book_medium, FontWeight.Medium), Font(R.font.book_semibold, FontWeight.SemiBold))
val Grid = FontFamily(Font(R.font.grid_regular, FontWeight.Normal), Font(R.font.grid_medium, FontWeight.Medium), Font(R.font.grid_semibold, FontWeight.SemiBold))

/** True for a look whose halo and rail marker keep the look's own colour, whatever picture is in focus. */
val G.haloOwn: Boolean get() = Look.now.haloOwn
/** The light a halo is drawn with: [art], the colour of the picture in focus, or the look's own. */
fun G.haloOf(art: Color): Color = Look.now.let { if (it.haloOwn) it.halo else art }
/** The small mark beside the page you are on: as the halo, unless the look keeps one line of colour for it. */
fun G.markOf(art: Color): Color = if (Look.now.spec.line != null) progress else haloOf(art)
/** A tile's own colour as this look shows it: a look without colour turns it into a grey of the same depth. */
fun G.tint(c: Color): Color = if (!Look.now.spec.mono) c else (0.16f + c.luminance() * 0.5f).coerceAtMost(0.6f).let { Color(it, it, it, c.alpha) }

/** The light a film leaves on a page once its picture has gone: its own colour, a grey of it in a black and white look, and none on a cinema's black. */
fun G.lightOf(film: Color): Color = if (Look.now.spec.scope) ground else androidx.compose.ui.graphics.lerp(ground, tint(film), if (Look.now.spec.light) 0.22f else 0.34f)

/**
 * The look in use. A grown-up's profile wears one of [Looks.adults]; Kids mode wears one of
 * [Looks.children]. While a film has the screen, a bright look lowers its lights: see [stage].
 */
object Look {
    private val made = HashMap<String, Palette>()
    /** Stronger contrast, as the profile chose under Accessibility. It works on every look. */
    var strong: Boolean
        get() = bold
        set(v) { if (v != bold) { bold = v; chosen = of(chosen.spec); child = child?.let { of(it.spec) }; guest = guest?.let { of(it.spec) } } }
    private var bold by mutableStateOf(false)
    fun of(spec: LookSpec): Palette = bold.let { s -> synchronized(made) { made.getOrPut(if (s) spec.id + "!" else spec.id) { Palette(spec, s) } } }

    private var chosen by mutableStateOf(of(Looks.aurora))
    /** The child's look while Kids mode is on, else nothing. */
    private var child by mutableStateOf<Palette?>(null)
    /** The look of the provider whose page is open, or was on the way to the page in view. It leaves with that page. */
    private var guest by mutableStateOf<Palette?>(null)
    fun guest(spec: LookSpec?) { if (spec?.id != guest?.id) guest = spec?.let(::of) }
    private val worn: Palette get() = child ?: guest ?: chosen
    /** True in the player and on the pages that play like a theatre: the room goes dark whatever the look. A title page stays in its look's own light. */
    var stage by mutableStateOf(false)
    /** True while a film has the whole screen: what has focus is then white in every look, and the film's own colour stands alone on its line. */
    var film by mutableStateOf(false)

    val now: Palette get() = worn.let { p -> if (stage && p.spec.stage != null) of(Looks.onStage(p.spec)) else p }
    /** The profile's own look, by name. An unknown name falls back to Aurora. */
    var id: String
        get() = chosen.id
        set(v) { chosen = of(Looks.adult(v)) }
    /** The child's look by name, or null to wear the grown-ups' one. */
    fun child(id: String?) { child = id?.let { of(Looks.child(it)) } }
    /** True for a look whose own pages are bright. Its title pages stay so; only the player and a theatre lower its lights. */
    val paper: Boolean get() = worn.spec.light
    /** True for the look without a sky. */
    val classic: Boolean get() = now.scene == Scene.Plain
}
