package app.aurora.silo.look

/** The faces a look sets its words in. Each app maps these to its own font files. */
enum class Face { Letters, Narrow, Serif, Wide, Round }

/** What a look paints behind its pages. */
enum class Scene { Plain, Aurora, Paper, Velvet, Blinds, Horizon, Night, Sea, Space, Jungle, Sweets }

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
    /** The big picture on Home stands in a frame instead of filling the screen. */
    val framed: Boolean = false,
    /** The line round that frame, run from one colour to the other. None for a bare edge. */
    val frameLine: List<Long> = emptyList(),
    /** How far the frame keeps from the top and the right edge, so the scene shows round it. */
    val frameTop: Int = 16, val frameEnd: Int = 24,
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
)

/**
 * The looks. Aurora is the app's own. Classic is the plain dark ground and red accent of the first
 * releases and stays for good. The other four are each a different room; the five for children are
 * each a different place.
 */
object Looks {
    val aurora = LookSpec(
        "aurora", "Aurora", "Northern light over a night sky",
        ground = 0xFF0B0C10, surface = 0xFF1A1C22, surfaceHi = 0xFF282B33, panel = 0xFA14161C,
        ink = 0xFFF5F5F2, inkDim = 0xFFCACAC9, muted = 0xFFA2A4AC,
        accent = 0xFF52E8B4, onAccent = 0xFF04241A, accentTo = 0xFF45C8F2, scene = Scene.Aurora,
    )
    val daylight = LookSpec(
        "daylight", "Daylight", "Warm paper and window light. The lights go down when you open a film",
        ground = 0xFFF5F0E6, surface = 0xFFFFFCF5, surfaceHi = 0xFFE7DFD0, panel = 0xFCFFFBF3,
        ink = 0xFF1D1A16, inkDim = 0xFF4A443B, muted = 0xFF6B6459,
        accent = 0xFFB93A12, onAccent = 0xFFFFFFFF, accentTo = 0xFFE08A1E,
        focus = 0xFFC93F14, onFocus = 0xFFFFFFFF, onArt = 0xFFFBF7EF, artShade = 0xFF1C1712,
        corner = 14, scene = Scene.Paper, framed = true, light = true, stage = "daylight-stage",
    )
    /** Daylight with the lights down: what a title page and the player wear in it. */
    private val daylightStage = LookSpec(
        "daylight-stage", "Daylight", "",
        ground = 0xFF17130F, surface = 0xFF28221B, surfaceHi = 0xFF3A3229, panel = 0xFA211B15,
        ink = 0xFFFBF7EF, inkDim = 0xFFD8D0C3, muted = 0xFFADA497,
        accent = 0xFFFF8A5C, onAccent = 0xFF2B0E03, accentTo = 0xFFF2B34C,
        focus = 0xFFFBF7EF, onFocus = 0xFF1D1A16, corner = 14,
    )
    val house = LookSpec(
        "house", "Picture House", "Red velvet, gold and a serif",
        ground = 0xFF16070B, surface = 0xFF2C1218, surfaceHi = 0xFF421C25, panel = 0xFA220C12,
        ink = 0xFFFBF0DC, inkDim = 0xFFDDC9AE, muted = 0xFFB39C86,
        accent = 0xFFE9B949, onAccent = 0xFF2A1803, accentTo = 0xFFF6DD94,
        focus = 0xFFF3CC6B, onFocus = 0xFF2A1206,
        corner = 6, names = Face.Serif, headings = Face.Serif, scene = Scene.Velvet,
        framed = true, frameLine = listOf(0xFFF6DD94, 0xFFB57B1E), frameTop = 24, frameEnd = 56,
    )
    val noir = LookSpec(
        "noir", "Noir", "Black and white, until you stand on a picture",
        ground = 0xFF000000, surface = 0xFF161616, surfaceHi = 0xFF2A2A2A, panel = 0xFA0E0E0E,
        ink = 0xFFFFFFFF, inkDim = 0xFFC8C8C8, muted = 0xFF9A9A9A,
        accent = 0xFFFFFFFF, onAccent = 0xFF000000,
        corner = 2, names = Face.Wide, headings = Face.Wide, scene = Scene.Blinds, mono = true,
    )
    val neon = LookSpec(
        "neon", "Neon", "A pink sun, a cyan grid and an open road",
        ground = 0xFF0F0722, surface = 0xFF221440, surfaceHi = 0xFF35205E, panel = 0xFA180C33,
        ink = 0xFFFDF5FF, inkDim = 0xFFD6C6EE, muted = 0xFFAD9BD0,
        accent = 0xFFFF5CA8, onAccent = 0xFF2E0218, accentTo = 0xFF3FE0FF,
        focus = 0xFF5CEBFF, onFocus = 0xFF07202E,
        corner = 18, scene = Scene.Horizon, slant = true,
        framed = true, frameLine = listOf(0xFFFF5CA8, 0xFF3FE0FF), frameTop = 16, frameEnd = 24,
    )
    val classic = LookSpec(
        "classic", "Classic", "The plain ground and red accent of the first releases",
        ground = 0xFF0F0F10, surface = 0xFF1C1C1E, surfaceHi = 0xFF2A2A2D, panel = 0xFA18181A,
        ink = 0xFFF5F5F2, inkDim = 0xFFCACAC5, muted = 0xFFA2A2A7,
        accent = 0xFFE8473B, onAccent = 0xFF000000,
    )

    val night = LookSpec(
        "night", "Bedtime", "Soft lights over a violet night",
        ground = 0xFF1C1A66, surface = 0xFF2F2A80, surfaceHi = 0xFF423CA0, panel = 0xFA241F70,
        ink = 0xFFFFFFFF, inkDim = 0xFFE3E0FF, muted = 0xFFBDB8F2,
        accent = 0xFFFFD23F, onAccent = 0xFF2A1B7A, focus = 0xFFFFD23F, onFocus = 0xFF2A1B7A,
        corner = 20, reading = Face.Round, names = Face.Round, scene = Scene.Night,
        marks = listOf(0xFFFF6B6B, 0xFFFFD23F, 0xFF4ECDC4, 0xFF7BD389, 0xFFFF9F1C, 0xFFB388FF, 0xFF64B5F6),
    )
    val sea = LookSpec(
        "sea", "Deep Sea", "Bubbles, fish and a sandy floor",
        ground = 0xFF063353, surface = 0xFF0E4F7E, surfaceHi = 0xFF155C8D, panel = 0xFA052B47,
        ink = 0xFFFFFFFF, inkDim = 0xFFD6F1FF, muted = 0xFFA9D6EE,
        accent = 0xFFFF9466, onAccent = 0xFF3B1302, focus = 0xFFFFE066, onFocus = 0xFF06304F,
        corner = 22, reading = Face.Round, names = Face.Round, scene = Scene.Sea,
        marks = listOf(0xFFFF9466, 0xFFFFE066, 0xFF7CF0D0, 0xFFFF8FB8, 0xFFA8E6FF, 0xFFC6F68D),
    )
    val space = LookSpec(
        "space", "Outer Space", "Planets, a rocket and more stars than you can count",
        ground = 0xFF0C0B2B, surface = 0xFF201C55, surfaceHi = 0xFF342E7C, panel = 0xFA15123F,
        ink = 0xFFFFFFFF, inkDim = 0xFFDBD8FF, muted = 0xFFB0ABE8,
        accent = 0xFF6CF0C2, onAccent = 0xFF04291D, focus = 0xFFFF7A59, onFocus = 0xFF2A0B02,
        corner = 20, reading = Face.Round, names = Face.Round, scene = Scene.Space,
        marks = listOf(0xFF6CF0C2, 0xFFFF7A59, 0xFFFFD166, 0xFFB79CFF, 0xFF6EC6FF, 0xFFFF9ACB),
    )
    val jungle = LookSpec(
        "jungle", "Jungle", "Big leaves, warm sun and a parrot",
        ground = 0xFF0A3224, surface = 0xFF124A36, surfaceHi = 0xFF1A5F46, panel = 0xFA08291D,
        ink = 0xFFFFFFFF, inkDim = 0xFFDDF5DF, muted = 0xFFAED9BA,
        accent = 0xFFFFC145, onAccent = 0xFF33210A, focus = 0xFFFFD447, onFocus = 0xFF17321F,
        corner = 24, reading = Face.Round, names = Face.Round, scene = Scene.Jungle,
        marks = listOf(0xFFFF7F50, 0xFFFFD447, 0xFFB7F171, 0xFF66D9E8, 0xFFFF9BC2, 0xFFFFB267),
    )
    val sweets = LookSpec(
        "sweets", "Sweet Shop", "A striped awning, lollipops and sprinkles",
        ground = 0xFFFFE9F0, surface = 0xFFFFFFFF, surfaceHi = 0xFFFFD3E2, panel = 0xFCFFF6F9,
        ink = 0xFF57163E, inkDim = 0xFF76345C, muted = 0xFF8A4C70,
        accent = 0xFFC2256B, onAccent = 0xFFFFFFFF, focus = 0xFFD62B73, onFocus = 0xFFFFFFFF, onArt = 0xFFFFF6FA, artShade = 0xFF3B0D2A,
        corner = 26, reading = Face.Round, names = Face.Round, scene = Scene.Sweets, framed = true, light = true, stage = "sweets-stage",
        marks = listOf(0xFFE9437F, 0xFFF0932B, 0xFF21A38B, 0xFF7E57C2, 0xFF2E86DE, 0xFFE056A0),
    )
    /** Sweet Shop after closing time, for a title page and the player. */
    private val sweetsStage = LookSpec(
        "sweets-stage", "Sweet Shop", "",
        ground = 0xFF3A0F2B, surface = 0xFF551C41, surfaceHi = 0xFF702A57, panel = 0xFA4A1637,
        ink = 0xFFFFF6FA, inkDim = 0xFFFFD6E6, muted = 0xFFE6A9C6,
        accent = 0xFFFF8FBC, onAccent = 0xFF3A0A22, focus = 0xFFFFE08A, onFocus = 0xFF4A1637,
        corner = 26, reading = Face.Round, names = Face.Round,
    )

    /** What a grown-up chooses from, in the order shown. */
    val adults = listOf(aurora, daylight, house, noir, neon, classic)
    /** What a child chooses from. */
    val children = listOf(night, sea, space, jungle, sweets)
    private val stages = listOf(daylightStage, sweetsStage)

    /** The look named [id], or the first of its kind. */
    fun adult(id: String?): LookSpec = adults.firstOrNull { it.id == id } ?: aurora
    fun child(id: String?): LookSpec = children.firstOrNull { it.id == id } ?: night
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
