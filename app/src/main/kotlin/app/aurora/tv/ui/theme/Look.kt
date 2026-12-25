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
class Palette(val spec: LookSpec) {
    val id get() = spec.id
    val name get() = spec.name
    val ground = Color(spec.ground)
    val surface = Color(spec.surface)
    val surfaceHi = Color(spec.surfaceHi)
    val panel = Color(spec.panel)
    val ink = Color(spec.ink)
    val inkDim = Color(spec.inkDim)
    val muted = Color(spec.muted)
    val accent = Color(spec.accent)
    val onAccent = Color(spec.onAccent)
    val accentTo = Color(spec.accentTo)
    val focus = Color(spec.focus)
    val onFocus = Color(spec.onFocus)
    val onArt = Color(spec.onArt)
    val artShade = Color(spec.artShade)
    val corner: Dp = spec.corner.dp
    /** The look's own light round what you stand on, and whether it keeps that light or takes the artwork's. */
    val halo = Color(spec.halo)
    val haloOwn: Boolean = spec.haloOwn
    val reading: FontFamily = spec.reading.family
    val names: FontFamily = spec.names.family
    val headings: FontFamily = spec.headings.family
    /** A lively scene stands behind the pages: quiet fills are then plates of colour, not glass. */
    val busy: Boolean = scene !in setOf(Scene.Plain, Scene.Aurora, Scene.Paper, Scene.Blinds)
    val scene: Scene get() = spec.scene
    val marks = spec.marks.map { Color(it) }
    val styles by lazy { Type.Styles(this) }
}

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

/**
 * The look in use. A grown-up's profile wears one of [Looks.adults]; Kids mode wears one of
 * [Looks.children]. While a film has the screen, a bright look lowers its lights: see [stage].
 */
object Look {
    private val made = HashMap<String, Palette>()
    fun of(spec: LookSpec): Palette = synchronized(made) { made.getOrPut(spec.id) { Palette(spec) } }

    private var chosen by mutableStateOf(of(Looks.aurora))
    /** The child's look while Kids mode is on, else nothing. */
    private var child by mutableStateOf<Palette?>(null)
    /** True on pages that belong to a film, and in the player: the room goes dark whatever the look. */
    var stage by mutableStateOf(false)

    /** True while a film has the whole screen: what has focus is then white in every look, and the film's own colour stands alone on its line. */
    var film by mutableStateOf(false)

    val now: Palette get() = (child ?: chosen).let { p -> if (stage && p.spec.stage != null) of(Looks.onStage(p.spec)) else p }
    /** The profile's own look, by name. An unknown name falls back to Aurora. */
    var id: String
        get() = chosen.id
        set(v) { chosen = of(Looks.adult(v)) }
    /** The child's look by name, or null to wear the grown-ups' one. */
    fun child(id: String?) { child = id?.let { of(Looks.child(it)) } }
    /** True for the look without a sky. */
    val classic: Boolean get() = now.scene == Scene.Plain
}
