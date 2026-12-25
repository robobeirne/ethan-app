package app.aurora.silo.look

import app.aurora.silo.discover.KidsLevel

/** The faces a look sets its words in. Each app maps these to its own font files. */
enum class Face { Letters, Narrow, Serif, Wide, Round, Book, Grid }

/** What a look paints behind its pages. */
enum class Scene { Plain, Aurora, Paper, Velvet, Blinds, Horizon, Night, Sea, Space, Jungle, Sweets, Concert, Pitch, Blocks, City }

/**
 * One look of the whole app, as plain numbers, so the TV, the phone and the iPhone wear the same.
 * Colours are 0xAARRGGBB. [stage] names the look a film's own page and the player wear, for a look
 * too bright to watch in.
 */
class LookSpec(
    val id: String, val name: String, val note: String,
    val ground: Long, val surface: Long, val surfaceHi: Long, val panel: Long,
    val ink: Long, val inkDim: Long, val muted: Long,
    val accent: Long, val onAccent: Long, val accentTo: Long = accent,
    val focus: Long = 0xFFFFFFFF, val onFocus: Long = 0xFF000000,
    /** Words and shade over artwork, whatever the page's own ink is. */
    val onArt: Long = ink, val artShade: Long = ground,
    val corner: Int = 12, val reading: Face = Face.Letters, val names: Face = Face.Narrow,
    val scene: Scene = Scene.Plain,
    /** The line round a picture a hand-held screen hangs on the page, run from one colour to the other. None for a bare edge. A television hangs none. */
    val frameLine: List<Long> = emptyList(),
    /** The face of the names above rows. */
    val headings: Face = reading,
    /** Names lean, like lettering on a car. */
    val slant: Boolean = false,
    /** Pictures are black and white until you stand on one. */
    val mono: Boolean = false,
    val light: Boolean = false,
    val stage: String? = null,
    /** One colour per row, in turn: the marks beside the names of a child's rows. */
    val marks: List<Long> = emptyList(),
    /** The big picture runs off the top and the right edge, and the bright page stands plain beside and under it. */
    val bleed: Boolean = false,
    /** The light round what you stand on is this look's own [halo]. Else it takes the colour of the artwork. */
    val haloOwn: Boolean = false, val halo: Long = focus,
    /** The outline of a child's cards, and how the card in focus moves. */
    val cut: Cut = Cut.Round, val sway: Sway = Sway.Still,
    /** The corner of a button, a chip and a small label. None for the round ends of a pill. */
    val control: Int? = null,
    /** The one line that carries this look's colour, on a film's progress and beside the page you are on. None for the usual ones. */
    val line: Long? = null,
    /** How wide a film's own card stands on a television, in dp, and how wide a poster does. */
    val wide: Int = 164, val poster: Int = 104,
    /** A film card is cut to the wide frame of the cinema on a television, and red marks what you press. */
    val scope: Boolean = false,
    /** The names above rows: their size, and the air between their letters as a share of it. */
    val headingSize: Int = 20, val headingAir: Float = 0f,
)

/**
 * The outline of a card, cut to the place it hangs in. [path] gives it as SVG path words for a card of
 * any size, so each app clips and rings its cards with the same line.
 */
enum class Cut {
    /** Plain rounded corners. */
    Round,
    /** Sides that swell a little, like a pillow. */
    Pillow,
    /** Corners so round the card is nearly a bubble. */
    Bubble,
    /** Corners planed off, like the window of a ship. */
    Hatch,
    /** Two corners swept round and two kept sharp, like a leaf. */
    Leaf,
    /** An edge of small scallops, like a biscuit. */
    Scallop,
    /** Two opposite corners cut off straight, like a pass on a ribbon. */
    Pass,
    /** Square at the top and drawn in at the foot, like the badge on a shirt. */
    Crest,
    /** Corners that go down in steps, as a round one does on a coarse screen. */
    Pixel,
    /** Four straight sides, none of them quite level: a frame of a comic. */
    Frame;

    /** The outline of a card [w] by [h], whose look rounds corners by [corner]. All in one unit. */
    fun path(w: Float, h: Float, corner: Float): String {
        val short = minOf(w, h)
        fun n(v: Float): String { val r = kotlin.math.round(v * 100) / 100; return r.toString() }
        fun rounded(a: Float, b: Float, c: Float, d: Float) = "M${n(a)},0 L${n(w - b)},0 A${n(b)},${n(b)} 0 0,1 ${n(w)},${n(b)} L${n(w)},${n(h - c)} A${n(c)},${n(c)} 0 0,1 ${n(w - c)},${n(h)} " +
            "L${n(d)},${n(h)} A${n(d)},${n(d)} 0 0,1 0,${n(h - d)} L0,${n(a)} A${n(a)},${n(a)} 0 0,1 ${n(a)},0 Z"
        return when (this) {
            Round -> minOf(corner, short / 2).let { rounded(it, it, it, it) }
            Bubble -> (short * 0.25f).let { rounded(it, it, it, it) }
            Leaf -> rounded(short * 0.30f, short * 0.06f, short * 0.30f, short * 0.06f)
            // Four long curves, each from the middle of one side to the middle of the next: no straight line anywhere.
            Pillow -> {
                val a = 0.975f; val b = 0.025f
                "M${n(w / 2)},0 C${n(w * a)},0 ${n(w)},${n(h * b)} ${n(w)},${n(h / 2)} C${n(w)},${n(h * a)} ${n(w * a)},${n(h)} ${n(w / 2)},${n(h)} " +
                    "C${n(w * b)},${n(h)} 0,${n(h * a)} 0,${n(h / 2)} C0,${n(h * b)} ${n(w * b)},0 ${n(w / 2)},0 Z"
            }
            Hatch -> {
                // Eight sides. Each corner is planed, and each new corner eased by a short curve.
                val c = minOf(corner, short * 0.17f); val e = c * 0.3f; val k = e * 0.7071f
                "M${n(c + e)},0 L${n(w - c - e)},0 Q${n(w - c)},0 ${n(w - c + k)},${n(k)} L${n(w - k)},${n(c - k)} Q${n(w)},${n(c)} ${n(w)},${n(c + e)} L${n(w)},${n(h - c - e)} Q${n(w)},${n(h - c)} ${n(w - k)},${n(h - c + k)} " +
                    "L${n(w - c + k)},${n(h - k)} Q${n(w - c)},${n(h)} ${n(w - c - e)},${n(h)} L${n(c + e)},${n(h)} Q${n(c)},${n(h)} ${n(c - k)},${n(h - k)} L${n(k)},${n(h - c + k)} Q0,${n(h - c)} 0,${n(h - c - e)} " +
                    "L0,${n(c + e)} Q0,${n(c)} ${n(k)},${n(c - k)} L${n(c - k)},${n(k)} Q${n(c)},0 ${n(c + e)},0 Z"
            }
            Pass -> { val c = short * 0.16f; "M0,0 L${n(w - c)},0 L${n(w)},${n(c)} L${n(w)},${n(h)} L${n(c)},${n(h)} L0,${n(h - c)} Z" }
            Crest -> { val c = short * 0.17f; val u = short * 0.07f; val e = short * 0.035f
                "M${n(e)},0 L${n(w - e)},0 Q${n(w)},0 ${n(w)},${n(e)} L${n(w)},${n(h - u - e)} Q${n(w)},${n(h - u)} ${n(w - e)},${n(h - u + e * 0.4f)} L${n(w - c)},${n(h)} L${n(c)},${n(h)} L${n(e)},${n(h - u + e * 0.4f)} Q0,${n(h - u)} 0,${n(h - u - e)} L0,${n(e)} Q0,0 ${n(e)},0 Z" }
            Pixel -> { val c = short * 0.045f; val d = c * 2
                "M${n(d)},0 L${n(w - d)},0 L${n(w - d)},${n(c)} L${n(w - c)},${n(c)} L${n(w - c)},${n(d)} L${n(w)},${n(d)} L${n(w)},${n(h - d)} L${n(w - c)},${n(h - d)} L${n(w - c)},${n(h - c)} L${n(w - d)},${n(h - c)} L${n(w - d)},${n(h)} " +
                    "L${n(d)},${n(h)} L${n(d)},${n(h - c)} L${n(c)},${n(h - c)} L${n(c)},${n(h - d)} L0,${n(h - d)} L0,${n(d)} L${n(c)},${n(d)} L${n(c)},${n(c)} L${n(d)},${n(c)} Z" }
            Frame -> { val c = short * 0.045f; "M${n(c * 0.5f)},${n(c)} L${n(w)},0 L${n(w - c)},${n(h - c * 0.4f)} L0,${n(h)} Z" }
            Scallop -> {
                // Whole scallops along each side, about a seventh of the short side wide, with the corners rounded by one more.
                val want = short * 0.145f
                val nx = maxOf(3, kotlin.math.round(w / want - ARC * 2).toInt()); val ny = maxOf(3, kotlin.math.round(h / want - ARC * 2).toInt())
                // The tip of every scallop touches the card's edge and none goes past it: the sides leave room for exactly one rise.
                val over = 2 * ARC
                val sx = (w * ny - over * h) / (nx * ny - over * over); val sy = (h - over * sx) / ny
                val left = ARC * sy; val top = ARC * sx; val rx = sx * 0.56f; val ry = sy * 0.56f
                val p = StringBuilder("M${n(left)},${n(top)}")
                for (i in 1..nx) p.append(" A${n(rx)},${n(rx)} 0 0,1 ${n(left + i * sx)},${n(top)}")
                for (i in 1..ny) p.append(" A${n(ry)},${n(ry)} 0 0,1 ${n(w - left)},${n(top + i * sy)}")
                for (i in 1..nx) p.append(" A${n(rx)},${n(rx)} 0 0,1 ${n(w - left - i * sx)},${n(h - top)}")
                for (i in 1..ny) p.append(" A${n(ry)},${n(ry)} 0 0,1 ${n(left)},${n(h - top - i * sy)}")
                p.append(" Z").toString()
            }
        }
    }

    private companion object {
        /** How high an arc rises over its chord when its radius is 0.56 of that chord. */
        const val ARC = 0.3078f
    }
}

/** Where a card in focus stands at one moment: moved by [dx] and [dy] dp, leaned by [turn] degrees, stretched. [hang] is where it hangs from, down its height. */
class Pose(val dx: Float = 0f, val dy: Float = 0f, val turn: Float = 0f, val wide: Float = 1f, val tall: Float = 1f, val hang: Float = 0.5f) {
    /** [share] of this pose, on the way to rest. */
    fun part(share: Float) = Pose(dx * share, dy * share, turn * share, 1f + (wide - 1f) * share, 1f + (tall - 1f) * share, hang)
}

/** How the card a child stands on moves, each place in its own way. Small, slow, and back at rest at the start and the end of each [LOOP]. */
enum class Sway {
    Still,
    /** Breathes, like someone asleep. */
    Breathe,
    /** Rides a swell. */
    Bob,
    /** Floats with no weight. */
    Drift,
    /** Swings from its top edge, like something on a vine. */
    Swing,
    /** Wobbles like jelly, then settles. */
    Jelly,
    /** Two short beats, and a rest. */
    Beat,
    /** Bounces, each time lower, like a ball let go. */
    Bounce,
    /** Up a step and down a step, with nothing in between. */
    Hop,
    /** Leans into the wind. */
    Dash;

    /** The pose [t] of the way through the loop, 0 to 1. */
    fun at(t: Float): Pose {
        val a = 2 * kotlin.math.PI.toFloat() * t; val s = kotlin.math.sin(a)
        return when (this) {
            Still -> Pose()
            Breathe -> { val z = 1f + 0.014f * (1f - kotlin.math.cos(a)) / 2f; Pose(wide = z, tall = z) }
            Bob -> Pose(dy = -2.6f * s, turn = 0.7f * kotlin.math.sin(2 * a))
            Drift -> Pose(dx = 1.6f * s, dy = -2.4f * (1f - kotlin.math.cos(a)) / 2f, turn = -0.9f * s)
            Swing -> Pose(turn = 1.5f * s, hang = 0f)
            Beat -> {
                fun hit(from: Float): Float { val q = (t - from) / 0.13f; return if (q > 0f && q < 1f) kotlin.math.sin(q * kotlin.math.PI.toFloat()) else 0f }
                val z = 1f + 0.018f * hit(0.02f) + 0.012f * hit(0.17f)
                Pose(wide = z, tall = z)
            }
            Bounce -> { val fade = (1f - t * 1.5f).coerceAtLeast(0f); Pose(dy = -3.8f * fade * fade * kotlin.math.abs(kotlin.math.sin(a * 2.5f))) }
            Hop -> Pose(dy = if (t in 0.04f..0.16f || t in 0.24f..0.36f) -3f else 0f)
            Dash -> Pose(dx = 2.4f * s * (1f - t), turn = -0.8f * s * (1f - t))
            Jelly -> { val fade = (1f - t * 1.6f).coerceAtLeast(0f); val q = 0.022f * fade * fade * kotlin.math.sin(a * 4); Pose(wide = 1f + q, tall = 1f - q) }
        }
    }

    /** The pose after [turns] loops of [all]. The last of them dies away, so the card comes to rest and never just stops. */
    fun fading(turns: Float, all: Int): Pose {
        if (turns >= all) return Pose()
        val left = (all - turns).coerceIn(0f, 1f)
        return at(turns % 1f).part(left * left * (3f - 2f * left))
    }

    companion object { /** One loop, in milliseconds. */ const val LOOP = 4_200 }
}

/**
 * The looks. Aurora is the app's own. Classic is the plain dark ground and red accent of the first
 * releases and stays for good. The other four are each a different room; those for children are
 * each a different place: five for small ones, and four more for the years from eight to twelve.
 */
object Looks {
    val aurora = LookSpec(
        "aurora", "Aurora", "Northern light over snow and still water",
        ground = 0xFF0B0C10, surface = 0xFF1A1C22, surfaceHi = 0xFF282B33, panel = 0xFA14161C,
        ink = 0xFFF5F5F2, inkDim = 0xFFCACAC9, muted = 0xFFA2A4AC,
        accent = 0xFF52E8B4, onAccent = 0xFF04241A, accentTo = 0xFF45C8F2, scene = Scene.Aurora,
    )
    val daylight = LookSpec(
        "daylight", "Daylight", "Warm paper and window light. The lights go down when a film starts",
        ground = 0xFFF5F0E6, surface = 0xFFFFFCF5, surfaceHi = 0xFFE7DFD0, panel = 0xFCFFFBF3,
        ink = 0xFF1D1A16, inkDim = 0xFF4A443B, muted = 0xFF6B6459,
        accent = 0xFFB93A12, onAccent = 0xFFFFFFFF, accentTo = 0xFFE08A1E,
        focus = 0xFFC93F14, onFocus = 0xFFFFFFFF, onArt = 0xFFFBF7EF, artShade = 0xFF1C1712,
        corner = 14, scene = Scene.Paper, bleed = true, light = true, stage = "daylight-stage", haloOwn = true,
    )
    /** Daylight with the lights down: what the player wears in it. */
    private val daylightStage = LookSpec(
        "daylight-stage", "Daylight", "",
        ground = 0xFF17130F, surface = 0xFF28221B, surfaceHi = 0xFF3A3229, panel = 0xFA211B15,
        ink = 0xFFFBF7EF, inkDim = 0xFFD8D0C3, muted = 0xFFADA497,
        accent = 0xFFFF8A5C, onAccent = 0xFF2B0E03, accentTo = 0xFFF2B34C,
        focus = 0xFFC93F14, onFocus = 0xFFFFFFFF, corner = 14, haloOwn = true, halo = 0xFFFF9A5C,
    )
    val house = LookSpec(
        "house", "Picture House", "A gilded theatre with the lights going down",
        ground = 0xFF16070B, surface = 0xFF2C1218, surfaceHi = 0xFF421C25, panel = 0xFA220C12,
        ink = 0xFFFBF0DC, inkDim = 0xFFDDC9AE, muted = 0xFFB39C86,
        accent = 0xFFE9B949, onAccent = 0xFF2A1803, accentTo = 0xFFF6DD94,
        focus = 0xFFF3CC6B, onFocus = 0xFF2A1206,
        corner = 6, reading = Face.Book, names = Face.Serif, headings = Face.Serif, scene = Scene.Velvet, haloOwn = true, halo = 0xFFFFB45C,
        frameLine = listOf(0xFFF6DD94, 0xFFB57B1E),
    )
    val noir = LookSpec(
        "noir", "Noir", "Black and white, until you stand on a picture",
        ground = 0xFF000000, surface = 0xFF161616, surfaceHi = 0xFF2A2A2A, panel = 0xFA0E0E0E,
        ink = 0xFFFFFFFF, inkDim = 0xFFC8C8C8, muted = 0xFF9A9A9A,
        accent = 0xFFFFFFFF, onAccent = 0xFF000000,
        corner = 2, names = Face.Wide, headings = Face.Wide, scene = Scene.Blinds, mono = true, haloOwn = true,
        control = 2,
    )
    val neon = LookSpec(
        "neon", "Neon", "A wet road by the sea, and a city lit in pink and blue",
        ground = 0xFF0F0722, surface = 0xFF221440, surfaceHi = 0xFF35205E, panel = 0xFA180C33,
        ink = 0xFFFDF5FF, inkDim = 0xFFD6C6EE, muted = 0xFFAD9BD0,
        accent = 0xFFFF5CA8, onAccent = 0xFF2E0218, accentTo = 0xFFFFA3CF,
        focus = 0xFF5CEBFF, onFocus = 0xFF07202E,
        corner = 18, reading = Face.Grid, scene = Scene.Horizon, slant = true, haloOwn = true, halo = 0xFFFF5CA8,
        frameLine = listOf(0xFFFF5CA8, 0xFF3FE0FF),
    )
    val classic = LookSpec(
        "classic", "Classic", "Pure black, the film from edge to edge, and one red",
        ground = 0xFF000000, surface = 0xFF1A1A1A, surfaceHi = 0xFF2B2B2B, panel = 0xFA141414,
        ink = 0xFFFFFFFF, inkDim = 0xFFCCCCCC, muted = 0xFFA0A0A0,
        accent = 0xFFFFFFFF, onAccent = 0xFF000000, line = 0xFFE8473B, corner = 2, control = 2, headings = Face.Narrow, wide = 208, poster = 116, scope = true,
    )

    val night = LookSpec(
        "night", "Bedtime", "A sleeping moon over a quiet village",
        ground = 0xFF1C1A66, surface = 0xFF2F2A80, surfaceHi = 0xFF423CA0, panel = 0xFA241F70,
        ink = 0xFFFFFFFF, inkDim = 0xFFE3E0FF, muted = 0xFFBDB8F2,
        accent = 0xFFFFD23F, onAccent = 0xFF2A1B7A, focus = 0xFFFFD23F, onFocus = 0xFF2A1B7A,
        corner = 20, reading = Face.Round, names = Face.Round, scene = Scene.Night, haloOwn = true, cut = Cut.Pillow, sway = Sway.Breathe,
        marks = listOf(0xFFFF6B6B, 0xFFFFD23F, 0xFF4ECDC4, 0xFF7BD389, 0xFFFF9F1C, 0xFFB388FF, 0xFF64B5F6),
    )
    val sea = LookSpec(
        "sea", "Deep Sea", "A friendly whale where the sun comes down",
        ground = 0xFF063353, surface = 0xFF0E4F7E, surfaceHi = 0xFF155C8D, panel = 0xFA052B47,
        ink = 0xFFFFFFFF, inkDim = 0xFFD6F1FF, muted = 0xFFA9D6EE,
        accent = 0xFFFF9466, onAccent = 0xFF3B1302, focus = 0xFFFFE066, onFocus = 0xFF06304F,
        corner = 22, reading = Face.Round, names = Face.Round, scene = Scene.Sea, haloOwn = true, cut = Cut.Bubble, sway = Sway.Bob,
        marks = listOf(0xFFFF9466, 0xFFFFE066, 0xFF7CF0D0, 0xFFFF8FB8, 0xFFA8E6FF, 0xFFC6F68D),
    )
    val space = LookSpec(
        "space", "Outer Space", "A ringed planet and a rocket on its way round it",
        ground = 0xFF070B14, surface = 0xFF1A2438, surfaceHi = 0xFF2B3A57, panel = 0xFA0F1626,
        ink = 0xFFFFFFFF, inkDim = 0xFFD5E2F5, muted = 0xFF9FB4D3,
        accent = 0xFFFF9A78, onAccent = 0xFF2A0B02, focus = 0xFF7BF0C8, onFocus = 0xFF04291D,
        corner = 14, reading = Face.Round, names = Face.Round, scene = Scene.Space, haloOwn = true, cut = Cut.Hatch, sway = Sway.Drift,
        marks = listOf(0xFF6CF0C2, 0xFFFF7A59, 0xFFFFD166, 0xFFB79CFF, 0xFF6EC6FF, 0xFFFF9ACB),
    )
    val jungle = LookSpec(
        "jungle", "Jungle", "Big leaves, warm sun and a toucan",
        ground = 0xFF0A3224, surface = 0xFF124A36, surfaceHi = 0xFF1A5F46, panel = 0xFA08291D,
        ink = 0xFFFFFFFF, inkDim = 0xFFDDF5DF, muted = 0xFFAED9BA,
        accent = 0xFFFFC145, onAccent = 0xFF33210A, focus = 0xFFFFD447, onFocus = 0xFF17321F,
        corner = 24, reading = Face.Round, names = Face.Round, scene = Scene.Jungle, haloOwn = true, cut = Cut.Leaf, sway = Sway.Swing,
        marks = listOf(0xFFFF7F50, 0xFFFFD447, 0xFFB7F171, 0xFF66D9E8, 0xFFFF9BC2, 0xFFFFB267),
    )
    val sweets = LookSpec(
        "sweets", "Sweet Shop", "A striped awning and a window full of sweets",
        ground = 0xFFFFE9F0, surface = 0xFFFFFFFF, surfaceHi = 0xFFFFD3E2, panel = 0xFCFFF6F9,
        ink = 0xFF4A2116, inkDim = 0xFF6A3A2B, muted = 0xFF7E4E3E,
        accent = 0xFFC2256B, onAccent = 0xFFFFFFFF, focus = 0xFFD62B73, onFocus = 0xFFFFFFFF, onArt = 0xFFFFF6FA, artShade = 0xFF3B0D2A,
        corner = 26, reading = Face.Round, names = Face.Round, scene = Scene.Sweets, bleed = true, light = true, stage = "sweets-stage", haloOwn = true, cut = Cut.Scallop, sway = Sway.Jelly,
        marks = listOf(0xFFE9437F, 0xFFF0932B, 0xFF21A38B, 0xFF7E57C2, 0xFF2E86DE, 0xFFE056A0),
    )
    /** Sweet Shop after closing time, for the player. */
    private val sweetsStage = LookSpec(
        "sweets-stage", "Sweet Shop", "",
        ground = 0xFF3A0F2B, surface = 0xFF551C41, surfaceHi = 0xFF702A57, panel = 0xFA4A1637,
        ink = 0xFFFFF6FA, inkDim = 0xFFFFD6E6, muted = 0xFFE6A9C6,
        accent = 0xFFFF8FBC, onAccent = 0xFF3A0A22, focus = 0xFFD62B73, onFocus = 0xFFFFFFFF, haloOwn = true, halo = 0xFFFF8FBC,
        corner = 26, reading = Face.Round, names = Face.Round, cut = Cut.Scallop, sway = Sway.Jelly,
    )

    val concert = LookSpec(
        "concert", "On Stage", "A big show, a second before it starts",
        ground = 0xFF150725, surface = 0xFF2B1346, surfaceHi = 0xFF3D1C61, panel = 0xFA1E0B33,
        ink = 0xFFFFFFFF, inkDim = 0xFFEBDCFA, muted = 0xFFC2A9DE,
        accent = 0xFFFF7AD3, onAccent = 0xFF33052A, accentTo = 0xFF8AECFF, focus = 0xFFFFC6EE, onFocus = 0xFF33052A,
        corner = 10, names = Face.Wide, scene = Scene.Concert, haloOwn = true, halo = 0xFFFF4FC3, cut = Cut.Pass, sway = Sway.Beat, frameLine = listOf(0xFFFF7AD3, 0xFF8AECFF),
        marks = listOf(0xFFFF7AD3, 0xFFB79CFF, 0xFF8AECFF, 0xFFFFE38A, 0xFF9BF5CF),
    )
    val pitch = LookSpec(
        "pitch", "Match Day", "Floodlights on, wet grass, minutes to kick-off",
        ground = 0xFF081625, surface = 0xFF13293F, surfaceHi = 0xFF1D3A56, panel = 0xFA0B1D30,
        ink = 0xFFFFFFFF, inkDim = 0xFFD9E8F3, muted = 0xFFA3BACC,
        accent = 0xFFC8FF4D, onAccent = 0xFF16250A, focus = 0xFFC8FF4D, onFocus = 0xFF16250A,
        corner = 8, names = Face.Narrow, headings = Face.Narrow, scene = Scene.Pitch, haloOwn = true, halo = 0xFFDDF3FF, cut = Cut.Crest, sway = Sway.Bounce, headingSize = 24,
        marks = listOf(0xFFC8FF4D, 0xFFFFFFFF, 0xFF63D6FF, 0xFFFFC145, 0xFFFF7F6B),
    )
    val blocks = LookSpec(
        "blocks", "Level Up", "Islands of blocks and a gate to the next world",
        ground = 0xFF15123B, surface = 0xFF26215E, surfaceHi = 0xFF352E7D, panel = 0xFA1B174A,
        ink = 0xFFFFFFFF, inkDim = 0xFFDEDBFF, muted = 0xFFB3ADE6,
        accent = 0xFF4FF0CB, onAccent = 0xFF05281F, focus = 0xFFFFB65C, onFocus = 0xFF321703,
        corner = 4, control = 4, names = Face.Grid, reading = Face.Grid, scene = Scene.Blocks, haloOwn = true, halo = 0xFFFFA63D, cut = Cut.Pixel, sway = Sway.Hop,
        marks = listOf(0xFF4FF0CB, 0xFFFFB65C, 0xFF9C8DFF, 0xFFFF8FB8, 0xFFFFE066),
    )
    val city = LookSpec(
        "city", "Hero City", "A comic-book town as the lights come on",
        ground = 0xFF101A36, surface = 0xFF1D2B52, surfaceHi = 0xFF2A3C6E, panel = 0xFA142143,
        ink = 0xFFFFFFFF, inkDim = 0xFFDCE5FA, muted = 0xFFA9B8DC,
        accent = 0xFFFF7A68, onAccent = 0xFF33070A, accentTo = 0xFFFFD23F, focus = 0xFFFFD23F, onFocus = 0xFF1C1503,
        corner = 3, control = 3, names = Face.Narrow, headings = Face.Narrow, slant = true, scene = Scene.City, haloOwn = true, halo = 0xFFFFD23F, cut = Cut.Frame, sway = Sway.Dash, headingSize = 24,
        marks = listOf(0xFFFFD23F, 0xFFFF7A68, 0xFF6EC6FF, 0xFFFFFFFF, 0xFF8FE3A0),
    )

    /** What a grown-up chooses from, in the order shown. */
    val adults = listOf(aurora, daylight, house, noir, neon, classic)
    /** The places of a small child. */
    val little = listOf(night, sea, space, jungle, sweets)
    /** The places of a child of eight to twelve. Outer Space has no face in it, so it stays for them. */
    val older = listOf(concert, pitch, blocks, city, space)
    /** Every place of a child, whatever the age. */
    val children = little + older.filter { it !in little }
    /** What a child of [level] chooses from: twelve-year-olds are not offered a sleepy moon, nor small ones a dark city. */
    fun places(level: KidsLevel): List<LookSpec> = if (level == KidsLevel.Older) older else little
    private val stages = listOf(daylightStage, sweetsStage)

    /** The look named [id], or the first of its kind. */
    fun adult(id: String?): LookSpec = adults.firstOrNull { it.id == id } ?: aurora
    fun child(id: String?): LookSpec = children.firstOrNull { it.id == id } ?: night
    /** The place a child of [level] wears who once chose [id]: that one while the age offers it, else the first the age does. */
    fun child(id: String?, level: KidsLevel): LookSpec = places(level).let { all -> all.firstOrNull { it.id == id } ?: all.first() }
    /** What [look] wears once a film has the screen. */
    fun onStage(look: LookSpec): LookSpec = look.stage?.let { s -> stages.first { it.id == s } } ?: look

    /** Every look there is, stages too: for tests. */
    val every get() = adults + children + stages
}

/** How far apart two colours stand, as the accessibility rules count it: 1 for none, 21 for black on white. */
fun contrast(a: Long, b: Long): Double {
    fun lum(c: Long): Double {
        fun ch(shift: Int): Double { val v = ((c shr shift) and 0xFF) / 255.0; return if (v <= 0.03928) v / 12.92 else kotlin.math.exp(kotlin.math.ln((v + 0.055) / 1.055) * 2.4) }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }
    val x = lum(a); val y = lum(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}
