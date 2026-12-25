package app.aurora.silo.look

import app.aurora.silo.look.Scenery.alpha
import app.aurora.silo.look.Scenery.beam
import app.aurora.silo.look.Scenery.candy
import app.aurora.silo.look.Scenery.canopy
import app.aurora.silo.look.Scenery.circle
import app.aurora.silo.look.Scenery.cloud
import app.aurora.silo.look.Scenery.coral
import app.aurora.silo.look.Scenery.cupcake
import app.aurora.silo.look.Scenery.fish
import app.aurora.silo.look.Scenery.leaf
import app.aurora.silo.look.Scenery.lolly
import app.aurora.silo.look.Scenery.mix
import app.aurora.silo.look.Scenery.n
import app.aurora.silo.look.Scenery.parrot
import app.aurora.silo.look.Scenery.spark
import app.aurora.silo.look.Scenery.trunks
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The scenes of [Scenery] as a television shows them: a wide page of 960 by 540 dp, where the look keeps one
 * sign on every page. Each scene comes in layers, so the page's pictures and words can stand between them:
 *
 * - [ground], what the page itself is made of;
 * - [sign], what hangs top right, beside the page's name, where no film's picture stands;
 * - [front], what keeps to the margin: a swag before everything along the top, or a hill along the foot, which every card passes before;
 * - [melt], what a big picture runs into at its foot.
 *
 * Each layer is painted once and kept.
 */
object Rooms {
    const val W = 960f
    const val H = 540f

    /** One layer: the part of the page it covers, and its marks in the page's own measure. */
    class Sheet(val left: Float, val top: Float, val wide: Float, val high: Float, val marks: List<Mark>)

    private fun down(from: Float, to: Float, vararg s: Pair<Float, Long>, path: String? = null) = Mark.Run(0f, from, 0f, to, s.toList(), path)
    private fun box(l: Float, t: Float, r: Float, b: Float) = "M${n(l)},${n(t)} L${n(r)},${n(t)} L${n(r)},${n(b)} L${n(l)},${n(b)} Z"

    // ------------------------------------------------ the ground

    /** What a page is made of. After eight in the evening ([late]) the stars burn lower. */
    fun ground(scene: Scene, late: Boolean = false): List<Mark> = when (scene) {
        Scene.Plain, Scene.Aurora -> emptyList()
        Scene.Paper, Scene.Blinds, Scene.Concert, Scene.Pitch, Scene.Blocks, Scene.City -> Scenery.of(scene, W, H, Scenery.Part.Ground)
        Scene.Velvet -> velvet()
        Scene.Horizon -> horizon()
        Scene.Night -> night(late)
        Scene.Sea -> sea()
        Scene.Space -> space()
        Scene.Jungle -> jungle()
        Scene.Sweets -> sweets()
    }

    /** The stage curtain closed: lit by a lamp at either side, and dark in the middle where the words are. */
    private fun velvet() = buildList {
        add(down(0f, H, 0f to 0xFF2A0A12, 1f to 0xFF16070B))
        folds(0f, W, 9) { x -> val side = minOf(x, W - x) / (W * 0.20f); (1f - side).coerceIn(0f, 1f).let { it * it } * if (x < W / 2) 0.62f else 0.95f }
        add(down(0f, H, 0f to 0x0016070B, 0.45f to 0x4016070B, 1f to 0x8C16070B))
        add(Mark.Run(0f, 0f, W, 0f, listOf(0f to 0x0016070B, 0.07f to 0x4D16070B, 0.18f to 0xCC16070B, 0.80f to 0xCC16070B, 0.93f to 0x4016070B, 1f to 0x0016070B)))
        add(Mark.Glow(W * 0.97f, 0f, 300f, 0x30FFB45C)); add(Mark.Glow(0f, 0f, 220f, 0x1FFFB45C))
    }

    /** Folds of velvet from [x0] to [x1], each as bright as [lit] says for its middle. */
    private fun MutableList<Mark>.folds(x0: Float, x1: Float, seed: Int, narrow: Float = 1f, lit: (Float) -> Float) {
        val r = Random(seed); var x = x0 - 12f * narrow
        // A fold turns from the light into its own shadow like a column: narrow highlight, broad cloth, a deep crease.
        while (x < x1) {
            val fold = (34f + r.nextFloat() * 30f) * narrow; val depth = 0.75f + r.nextFloat() * 0.25f; val l = lit(x + fold / 2).coerceIn(0f, 1f)
            val hi = mix(0xFF4B1321, 0xFFB23248, l * depth); val cloth = mix(0xFF300C16, 0xFF701B2C, l); val crease = mix(0xFF120408, 0xFF24070E, l)
            val a = maxOf(x, x0); val b = minOf(x + fold + 0.6f, x1)
            add(Mark.Run(x, 0f, x + fold, 0f, listOf(0f to crease, 0.10f to mix(crease, cloth, 0.6f), 0.26f to mix(cloth, hi, 0.7f), 0.34f to hi, 0.44f to mix(cloth, hi, 0.6f), 0.66f to cloth, 0.86f to mix(crease, cloth, 0.45f), 1f to crease), box(a, 0f, b, H)))
            x += fold
        }
    }

    /** Where Neon's road meets its sky, on a page of words. */
    const val HORIZON = 490f
    private const val SUN = 122f

    /** Dusk, and nothing in it: a page with cards and words on it has no line that could run through them. */
    private fun horizon() = buildList {
        add(down(0f, H, 0f to 0xFF12092A, 0.45f to 0xFF160A33, 1f to 0xFF210D3C))
        add(Mark.Glow(W * 0.84f, HORIZON, 330f, 0x33FF5CA8)); add(Mark.Glow(W * 0.30f, HORIZON, 260f, 0x145B3CFF))
    }

    /** The upper half of the sun: true circles cut by bars of dusk that widen towards the road. [a] is how strongly it burns. */
    private fun MutableList<Mark>.sun(cx: Float, cy: Float, a: Float) {
        val r = SUN; val bars = 6; val step = r / bars
        fun half(y: Float) = sqrt((r * r - (cy - y) * (cy - y)).coerceAtLeast(0f))
        repeat(bars) { b ->
            val y0 = cy - r + b * step; val y1 = y0 + step - (0.6f + b * 0.95f)
            val top = half(y0); val foot = half(y1)
            add(Mark.Run(0f, cy - r, 0f, cy, listOf(0f to alpha(0xFFE08A, a), 0.42f to alpha(0xFF8A92, a), 1f to alpha(0xFF3D9A, a)),
                "M${n(cx - foot)},${n(y1)} A${n(r)},${n(r)} 0 0,1 ${n(cx - top)},${n(y0)} L${n(cx + top)},${n(y0)} A${n(r)},${n(r)} 0 0,1 ${n(cx + foot)},${n(y1)} Z"))
        }
    }

    /** The line where the road begins, brightest under the sun and faint by the menu, and the road itself below it. */
    private fun MutableList<Mark>.road(a: Float, y: Float = HORIZON, line: Boolean = true) {
        val vx = W * 0.84f; val lines = StringBuilder()
        for (q in -14..5) lines.append("M${n(vx + q * 46f)},${n(y)} L${n(vx + q * 170f)},${n(H)} ")
        for (t in listOf(0.10f, 0.30f, 0.62f)) lines.append("M0,${n(y + (H - y) * t)} L${n(W)},${n(y + (H - y) * t)} ")
        add(Mark.Shape(lines.toString(), alpha(0xC86BFF, 0.34f * a), 1f))
        // Towards the menu the road goes under the dark.
        add(Mark.Run(0f, 0f, W, 0f, listOf(0f to 0xFF130826, 0.12f to 0xF2130826, 0.55f to 0x59130826, 0.8f to 0x00130826), box(0f, y, W, H)))
        if (line) glowing(y, a)
    }

    /** A line of pink light from one side of the page to the other: a soft bloom, widest under the sun and thin towards the menu, and a bright thread through it. */
    private fun MutableList<Mark>.glowing(y: Float, a: Float) {
        val wide = 13f
        add(down(y - wide, y + wide, 0f to 0x00FF5CA8, 0.5f to alpha(0xFF5CA8, 0.42f * a), 1f to 0x00FF5CA8, path = "M${n(W * 0.30f)},${n(y - 0.5f)} L${n(W * 0.84f)},${n(y - wide)} L${n(W)},${n(y - wide * 0.8f)} L${n(W)},${n(y + wide * 0.8f)} L${n(W * 0.84f)},${n(y + wide)} L${n(W * 0.30f)},${n(y + 0.5f)} Z"))
        add(Mark.Run(0f, 0f, W, 0f, listOf(0f to alpha(0xFF9ACB, 0.08f * a), 0.34f to alpha(0xFF9ACB, 0.22f * a), 0.62f to alpha(0xFF9ACB, 0.62f * a), 0.84f to alpha(0xFFE3F1, a), 1f to alpha(0xFF9ACB, 0.7f * a)), box(0f, y - 0.7f, W, y + 0.7f)))
    }

    /** Stars over the whole page, faint enough to read on. */
    private fun MutableList<Mark>.stars(count: Int, seed: Int, foot: Float, a: Float) {
        val r = Random(seed)
        repeat(count) { val x = r.nextFloat() * W; val y = r.nextFloat() * foot; add(Mark.Dot(x, y, 0.5f + r.nextFloat() * 0.8f, alpha(0xFFFFFF, (0.14f + r.nextFloat() * 0.34f) * a))) }
    }

    /** Hills from one side of the page to the other, round [top], each hump up to [rise] higher or lower. */
    private fun ridge(top: Float, rise: Float, humps: Int, seed: Int): (Float) -> Float {
        val r = Random(seed); val at = List(humps + 2) { top + (r.nextFloat() * 2 - 1) * rise }; val b = W / humps
        return { x -> val i = (x / b).toInt().coerceIn(0, humps); val t = x / b - i; at[i] + (at[i + 1] - at[i]) * (1 - cos(t * PI.toFloat())) / 2 }
    }
    private fun land(line: (Float) -> Float): String { val p = StringBuilder("M0,${n(H)} L0,${n(line(0f))}"); var x = 12f; while (x <= W) { p.append(" L${n(x)},${n(line(x))}"); x += 12f }; return p.append(" L${n(W)},${n(H)} Z").toString() }

    private fun night(late: Boolean) = buildList {
        add(down(0f, H, 0f to 0xFF2A1B7A, 0.5f to 0xFF1D2272, 1f to 0xFF123064))
        add(Mark.Glow(W * 0.88f, 54f, 260f, 0x3DFF6BD6)); add(Mark.Glow(W * 0.40f, 560f, 320f, 0x2640E0D0))
        stars(90, 21, 400f, if (late) 0.45f else 1f)
        add(Mark.Shape(land(ridge(438f, 26f, 5, 3)), 0xFF1C2A74)); add(Mark.Shape(land(ridge(478f, 20f, 7, 8)), 0xFF172463))
    }

    private fun sea() = buildList {
        add(down(0f, H, 0f to 0xFF1A86BD, 0.24f to 0xFF0E6297, 0.62f to 0xFF08406A, 1f to 0xFF063050))
        // Light from the surface: soft beams, all from one sun, that reach the first row and die there.
        repeat(6) { i -> add(beam(W * (0.30f + i * 0.13f), 70f + (i * 53 % 60), -150f - i * 10, H, 0.22f - 0.015f * i, 0xCFF3FF)) }
        add(down(0f, H, 0.05f to 0x0008406A, 0.36f to 0x8008406A, 0.62f to 0xF208406A, 0.80f to 0xFF073A5F, 1f to 0xFF063050))
        add(Mark.Shape(land(ridge(436f, 34f, 4, 5)), 0xFF0A4167)); add(Mark.Shape(land(ridge(488f, 18f, 6, 12)), 0xFF0D4B73))
        reef()
    }

    private fun MutableList<Mark>.weed(x: Float, t: Float, c: Long, wide: Float) =
        add(Mark.Shape("M${n(x - wide)},${n(H)} C${n(x - wide - 9)},${n(H - t * 0.35f)} ${n(x + 9)},${n(H - t * 0.6f)} ${n(x)},${n(H - t)} C${n(x + 17)},${n(H - t * 0.55f)} ${n(x + wide - 9)},${n(H - t * 0.35f)} ${n(x + wide)},${n(H)} Z", c))

    /** What grows on the sea bed, behind the rows: a card passes before it, and only the sand passes before a card. */
    private fun MutableList<Mark>.reef() {
        for ((x, t) in listOf(76f to 40f, 88f to 28f, 250f to 44f, 263f to 30f, 430f to 34f, 588f to 44f, 601f to 31f, 776f to 40f, 789f to 28f)) weed(x, t, if (t > 32f) 0xFF15806B else 0xFF1E9C82, 3.6f)
        coral(168f, 534f, 32f, 0xFFD9604F); coral(352f, 536f, 34f, 0xFFB04C72); coral(512f, 534f, 29f, 0xFFE08A55); coral(690f, 536f, 35f, 0xFFD9604F); coral(866f, 534f, 32f, 0xFFB04C72)
        weed(953f, 150f, 0xFF11705F, 6f); weed(942f, 104f, 0xFF1E9C82, 5f); weed(959f, 80f, 0xFF26B090, 5f)
    }

    /** Far off, a shoal on its way: small, pale, and one with the water. It swims behind the rows. */
    val shoal: Sheet by lazy { Sheet(560f, 340f, 170f, 60f, buildList {
        for ((x, y, s) in listOf(Triple(600f, 372f, 0.15f), Triple(626f, 362f, 0.17f), Triple(640f, 380f, 0.14f), Triple(664f, 368f, 0.18f), Triple(690f, 378f, 0.15f), Triple(706f, 362f, 0.13f)))
            add(Mark.Shape("M${n(x - 46 * s)},${n(y)} Q${n(x)},${n(y - 34 * s)} ${n(x + 40 * s)},${n(y)} L${n(x + 72 * s)},${n(y - 24 * s)} L${n(x + 72 * s)},${n(y + 24 * s)} L${n(x + 40 * s)},${n(y)} Q${n(x)},${n(y + 34 * s)} ${n(x - 46 * s)},${n(y)} Z", 0x4D8FD8EE))
    }) }

    private fun space() = buildList {
        add(down(0f, H, 0f to 0xFF0C1530, 0.5f to 0xFF0A1024, 1f to 0xFF0A1426))
        add(Mark.Glow(W * 0.80f, 10f, 330f, 0x3D1FA5A0)); add(Mark.Glow(W * 0.98f, 90f, 230f, 0x33FF6A4D)); add(Mark.Glow(W * 0.50f, -20f, 200f, 0x2B4E6BFF))
        // A band of far stars from corner to corner, and a cloud of gas low on the left, so the lower page is sky too.
        add(Mark.Glow(W * 0.20f, 470f, 300f, 0x2E6B4EFF)); add(Mark.Glow(W * 0.62f, 400f, 260f, 0x1F2FB7C9))
        stars(150, 17, 500f, 0.95f)
        // Two far worlds low on the right, so a page with few rows is still a place.
        add(Mark.Glow(884f, 418f, 74f, 0x2E9C7BFF)); add(Mark.Run(866f, 400f, 902f, 436f, listOf(0f to 0xFFB9A6F2, 0.55f to 0xFF6F5BB8, 1f to 0xFF2C2560), circle(884f, 418f, 20f)))
        add(Mark.Shape(circle(877f, 412f, 4f), 0x40302861)); add(Mark.Shape(circle(889f, 425f, 2.8f), 0x40302861)); add(Mark.Run(808f, 448f, 820f, 460f, listOf(0f to 0xFF7FE3D2, 1f to 0xFF1D5A63), circle(814f, 454f, 6f)))
        spark(916f, 332f, 4f, 0x73CFF7FF); spark(724f, 368f, 4.5f, 0x80FFF3C4); spark(520f, 392f, 3f, 0x66FFFFFF)
    }

    private fun jungle() = buildList {
        add(down(0f, H, 0f to 0xFF2F8A4E, 0.22f to 0xFF17694A, 0.55f to 0xFF0C4740, 1f to 0xFF072C26))
        add(Mark.Glow(W * 0.74f, -30f, 380f, 0x8CFFE27A))
        // Three walls of forest, each its own green: yellow where the sun is, blue in the deep.
        canopy(W, 150f, H, 13, 30f, 0x4D2C8C55); trunks(W, H, listOf(0.60f, 0.78f, 0.95f), 8f, 0x33104B35)
        canopy(W, 262f, H, 9, 38f, 0x73105A4C); canopy(W, 404f, H, 7, 34f, 0x99093B36)
        // Shafts of sun come through the leaves and reach the row.
        repeat(4) { i -> add(beam(W * (0.44f + i * 0.14f), 74f - i * 8, -250f, H + 20f, 0.16f - i * 0.02f, 0xFFF0B0)) }
        // The shadow of big leaves overhead falls across the ground.
        for ((x, y, len, turn) in listOf(listOf(250f, 330f, 250f, 0.5f), listOf(470f, 470f, 230f, -0.4f), listOf(690f, 300f, 240f, 0.9f), listOf(150f, 520f, 190f, -0.7f))) shade(x, y, len, turn)
        // The frame at both sides: dark leaves close to the eye.
        for ((y, len, turn) in listOf(Triple(140f, 66f, 0.50f), Triple(238f, 58f, -0.35f), Triple(330f, 70f, 0.42f), Triple(430f, 60f, -0.30f))) add(Mark.Shape(leafy(-22f, y, len, turn), 0x59052019))
        for ((y, len, turn) in listOf(Triple(176f, 60f, 2.7f), Triple(262f, 54f, 3.5f), Triple(352f, 66f, 2.75f))) leaf(W + 16f, y, len, turn, 0xFF145C3C, 0xFF19694A)
        // Undergrowth from side to side, taller towards the right-hand edge.
        val r = Random(31); var x = 60f
        while (x < W) { val len = 30f + r.nextFloat() * 14f; leaf(x, 546f, len, -PI.toFloat() / 2 + (r.nextFloat() - 0.5f) * 1.5f, 0xFF0F4B36, 0xFF135A41); x += 17f }
        leaf(W + 6, 552f, 58f, -2.0f, 0xFF145C3C, 0xFF19694A); leaf(W + 8, 548f, 84f, -1.75f, 0xFF1F8F58, 0xFF27A366)
    }

    private fun leafy(x: Float, y: Float, len: Float, turn: Float): String {
        val co = cos(turn); val si = sin(turn)
        fun p(u: Float, v: Float) = "${n(x + (u * co - v * si) * len)},${n(y + (u * si + v * co) * len)}"
        return "M${p(0f, 0f)} C${p(0.22f, -0.30f)} ${p(0.70f, -0.24f)} ${p(1f, 0f)} C${p(0.70f, 0.24f)} ${p(0.22f, 0.30f)} ${p(0f, 0f)} Z"
    }
    private fun MutableList<Mark>.shade(x: Float, y: Float, len: Float, turn: Float) { for (k in -2..2) add(Mark.Shape(leafy(x, y, len * (1f - 0.08f * k * k), turn + k * 0.55f), 0x1003140F)) }

    private fun sweets() = buildList {
        add(down(0f, H, 0f to 0xFFFFE1EB, 0.55f to 0xFFFFEAEE, 1f to 0xFFFFF1E2))
        // The paper on the shop's wall: broad stripes, a breath apart from the ground.
        val b = 40f; repeat(12) { i -> add(Mark.Shape(box(b * (2 * i + 1), 0f, b * (2 * i + 2), H), 0x59FFFFFF)) }
        add(Mark.Glow(W * 0.80f, -20f, 380f, 0x73FFFFFF))
        // On the counter: cakes, sweets, and the lollies in their own corner.
        lolly(938f, 440f, 13f, 90f, 0xFFFF86B3, 0xFFFFFFFF); lolly(951f, 402f, 14f, 130f, 0xFFB79CFF, 0xFFFFFFFF); lolly(953f, 470f, 11f, 60f, 0xFF7ED9C3, 0xFFFFFFFF)
        for ((cx, k) in listOf(128f to 0, 356f to 1, 584f to 0, 812f to 1)) cupcake(cx, 529f, 0.34f, if (k == 0) 0xFFFFB3CF else 0xFFA7E6D6, if (k == 0) 0xFFF789B3 else 0xFF7ED9C3)
        for ((cx, c) in listOf(236f to 0xFF7ED9C3, 474f to 0xFFFFB84D, 700f to 0xFFB79CFF)) candy(cx, 519f, 5.5f, 0.2f, c)
    }

    // ------------------------------------------------ the sign

    /** What hangs beside a page's name: the moon, the fish, the rocket. A page away from Home shows it smaller, from the same corner. */
    fun sign(scene: Scene, late: Boolean = false): Sheet? = when (scene) {
        Scene.Night -> Sheet(480f, 0f, 480f, 180f, Scenery.of(scene, W, H, Scenery.Part.Sign).map { m -> if (late && m is Mark.Dot && m.r < 1.8f) Mark.Dot(m.x, m.y, m.r, (m.color and 0xFFFFFF) or ((m.color ushr 24) * 45 / 100 shl 24)) else m })
        Scene.Sea -> Sheet(560f, 0f, 400f, 128f, buildList {
            // Three depths: one close by, one behind it, and some so far off that the water has nearly taken them.
            fish(W - 268f, 92f, 0.22f, 0xFF7FC4DC, 0xFF5BA6C4, 0xFF93D2E6); fish(W - 232f, 104f, 0.18f, 0xFF7FC4DC, 0xFF5BA6C4, 0xFF93D2E6); fish(W - 300f, 106f, 0.16f, 0xFF7FC4DC, 0xFF5BA6C4, 0xFF93D2E6)
            fish(W - 262f, 48f, 0.46f, 0xFFFF9CC1, 0xFFE9669A, 0xFFFFD3E4)
            val r = Random(14)
            repeat(8) { i -> val d = (1.6f + r.nextFloat() * 3.2f); val x = W - 190f - r.nextFloat() * 18; val y = 10f + i * 8f
                add(Mark.Shape(circle(x, y, d), 0x8CFFFFFF, 0.9f)); add(Mark.Dot(x - d * 0.3f, y - d * 0.35f, d * 0.26f, 0xCCFFFFFF)) }
            fish(W - 108f, 62f, 1.12f, 0xFFFFB05E, 0xFFF27B3C, 0xFFFFE9A6)
        })
        Scene.Space -> Sheet(480f, 0f, 480f, 176f, Scenery.of(scene, W, H, Scenery.Part.Sign))
        Scene.Jungle -> Sheet(660f, 0f, 300f, 128f, buildList { perch(0f) })
        Scene.Sweets -> Sheet(680f, 0f, 280f, 160f, Scenery.of(scene, W, H, Scenery.Part.Sign))
        else -> null
    }

    /** The parrot's branch and the big leaves it grows from, [y] down the page. */
    private fun MutableList<Mark>.perch(y: Float) {
        leaf(W + 8, y - 10f, 122f, 2.86f, 0xFF17714A, 0xFF1C8055); leaf(W + 6, y - 14f, 116f, 2.02f, 0xFF17714A, 0xFF1C8055); leaf(W + 8, y - 16f, 118f, 2.44f, 0xFF27A063, 0xFF34B673)
        // The branch keeps well above the row, tail and all.
        val by = y + 62f
        add(down(y, y + H, 0f to 0xFF9A6236, 0.11f to 0xFF9A6236, 0.14f to 0xFF6B4122, 1f to 0xFF6B4122, path = "M${n(W)},${n(by - 9)} C${n(W - 70)},${n(by - 4)} ${n(W - 130)},${n(by - 3)} ${n(W - 262)},${n(by + 9)} C${n(W - 150)},${n(by + 7)} ${n(W - 70)},${n(by + 8)} ${n(W)},${n(by + 9)} Z"))
        leaf(W - 236, by + 5, 34f, 2.5f, 0xFF27A063, 0xFF34B673); leaf(W - 214, by + 3, 30f, -2.2f, 0xFF1F8F58, 0xFF27A366); leaf(W - 96, by - 3, 34f, -2.0f, 0xFF27A063, 0xFF34B673)
        parrot(W - 158, by - 27, 0.80f)
    }

    /** The jungle's perch away from the page's top edge: the same branch with the whole of its leaves. */
    val perch: Sheet by lazy { Sheet(660f, 0f, 300f, 220f, buildList { leaf(W + 10, 78f, 96f, -2.50f, 0xFF17714A, 0xFF1C8055); perch(92f) }) }

    // ------------------------------------------------ before everything

    /** What stands before the rows and the words, inside the margin every page keeps free: along the top, or along the foot. */
    fun front(scene: Scene): Sheet? = when (scene) {
        Scene.Velvet -> Sheet(0f, 0f, W, 28f, Scenery.of(scene, W, H * 0.8f, Scenery.Part.Hem))
        Scene.Night -> foot(150f) {
            val line = ridge(521f, 6f, 6, 4)
            // A village asleep along the hill, with a lamp still on here and there. The nearest house stands clear of the last card.
            for ((x, s, on) in listOf(Triple(104f, 0.36f, 1), Triple(128f, 0.30f, 0), Triple(302f, 0.34f, 1), Triple(468f, 0.36f, 0), Triple(492f, 0.32f, 1), Triple(690f, 0.36f, 1), Triple(714f, 0.30f, 0))) house(x, line(x) - 21 * s + 2, s, on == 1)
            for (x in listOf(84f, 154f, 280f, 326f, 444f, 660f, 742f, 830f, 846f)) pine(x, line(x) + 2, 0.6f + (x % 7) / 20f)
            add(Mark.Glow(944f, 500f, 40f, 0x40FFD23F))
            add(Mark.Run(0f, 512f, 0f, H, listOf(0f to 0xFF1A2A6E, 1f to 0xFF101B4C), land(line)))
            house(944f, line(944f) - 15, 0.74f, true)
        }
        Scene.Sea -> foot(30f) {
            val line = ridge(523f, 5f, 5, 6)
            add(Mark.Run(0f, 514f, 0f, H, listOf(0f to 0xFF7FA593, 0.35f to 0xFF4F8088, 1f to 0xFF1F546F), land(line)))
            val r = Random(3); repeat(26) { val x = 70f + r.nextFloat() * 880f; add(Mark.Dot(x, line(x) + 5 + r.nextFloat() * 9, 0.7f + r.nextFloat() * 1.1f, 0x59FFFFFF)) }
            for (x in listOf(214f, 640f)) star(x, line(x) + 6, 6f, 0xFFFFB05E)
        }
        Scene.Space -> foot(70f) {
            // The edge of a new world from one side of the page to the other, under a thin line of air.
            val wr = 5200f; val wx = 480f; val wy = 507f + wr
            fun arc(up: Float) = "M0,${n(wy - sqrt((wr + up) * (wr + up) - wx * wx))} A${n(wr + up)},${n(wr + up)} 0 0,1 ${n(W)},${n(wy - sqrt((wr + up) * (wr + up) - wx * wx))}"
            add(down(490f, 520f, 0f to 0x006CF0E4, 0.6f to 0x406CF0E4, 1f to 0x806CF0E4, path = arc(15f) + " L${n(W)},${n(H)} L0,${n(H)} Z"))
            add(down(505f, H, 0f to 0xFF1C5A66, 0.4f to 0xFF123A48, 1f to 0xFF0A1C28, path = arc(0f) + " L${n(W)},${n(H)} L0,${n(H)} Z"))
            add(Mark.Shape(arc(0f), 0xE6C9FFF8, 1.4f))
            for ((x, y, rr) in listOf(Triple(170f, 527f, 17f), Triple(214f, 534f, 8f), Triple(404f, 524f, 11f), Triple(590f, 529f, 20f), Triple(650f, 521f, 7f), Triple(806f, 528f, 13f))) {
                fun ring(cy: Float, q: Float) = "M${n(x - q)},${n(cy)} a${n(q)},${n(q * 0.28f)} 0 1,0 ${n(2 * q)},0 a${n(q)},${n(q * 0.28f)} 0 1,0 ${n(-2 * q)},0 Z"
                add(Mark.Shape(ring(y, rr), 0xFF2A6E78)); add(Mark.Shape(ring(y + rr * 0.06f, rr * 0.86f), 0xFF0B2632))
            }
            // Someone lives here: a dome with its lamp on, and a flag.
            val g = 512.5f
            add(Mark.Glow(944f, g - 5, 30f, 0x40FFD98A)); add(Mark.Run(932f, 0f, 958f, 0f, listOf(0f to 0xFFF2F6FF, 1f to 0xFF8FA3CF), "M931,${n(g)} A13,13 0 0,1 957,${n(g)} Z"))
            add(Mark.Shape("M940,${n(g)} L940,${n(g - 6)} A4,4 0 0,1 948,${n(g - 6)} L948,${n(g)} Z", 0xFFFFD166))
            add(Mark.Shape("M68,523 L68,501", 0xFFE6ECFF, 1.4f)); add(Mark.Shape("M68,501 L81,505 L68,510 Z", 0xFFFF7A86))
        }
        Scene.Jungle -> foot(40f) {
            // The low leaves close to the eye. The tall ones stand behind the rows.
            val r = Random(31); var x = 66f
            while (x < 950f) { val len = 15f + r.nextFloat() * 8f; val far = r.nextBoolean(); leaf(x, 548f, len, -PI.toFloat() / 2 + (r.nextFloat() - 0.5f) * 1.7f, if (far) 0xFF1F8F58 else 0xFF17714A, if (far) 0xFF2DAE6C else 0xFF1F8A5B); x += 20f + r.nextFloat() * 9f }
            for ((fx, c) in listOf(196f to 0xFFFF9BC2, 452f to 0xFFFFD447, 733f to 0xFFFF7F50)) flower(fx, 530f, 5f, c)
        }
        Scene.Sweets -> foot(16f) {
            // The counter under its lace. What stands on it stands behind the rows.
            add(down(526f, H, 0f to 0xFFFF9EC2, 1f to 0xFFF27FAB, path = box(0f, 528f, W, H)))
            val k = 60; val b = W / k; val lace = StringBuilder("M0,527 L${n(W)},527 L${n(W)},532 "); for (i in k downTo 1) lace.append("A${n(b / 2)},${n(b / 2)} 0 0,1 ${n((i - 1) * b)},532 ")
            add(Mark.Shape(lace.append("Z").toString(), 0xFFFFFFFF)); repeat(k) { i -> add(Mark.Dot((i + 0.5f) * b, 533.5f, 1.4f, 0xFFFFB9D2)) }
        }
        else -> null
    }

    private fun foot(high: Float, marks: MutableList<Mark>.() -> Unit) = Sheet(0f, H - high, W, high, buildList(marks))

    private fun MutableList<Mark>.house(x: Float, y: Float, s: Float, lamp: Boolean) {
        if (lamp) add(Mark.Glow(x, y + 6 * s, 30 * s, 0x33FFD23F))
        add(Mark.Shape("M${n(x - 15 * s)},${n(y + 22 * s)} L${n(x - 15 * s)},${n(y)} L${n(x - 20 * s)},${n(y)} L${n(x)},${n(y - 17 * s)} L${n(x + 20 * s)},${n(y)} L${n(x + 15 * s)},${n(y)} L${n(x + 15 * s)},${n(y + 22 * s)} Z M${n(x + 7 * s)},${n(y - 9 * s)} l0,${n(-8 * s)} l${n(5 * s)},0 l0,${n(12 * s)} Z", 0xFF0F1B49))
        if (lamp) add(Mark.Shape(box(x - 5 * s, y + 3 * s, x + 5 * s, y + 13 * s), 0xFFFFDF7A))
        if (lamp && s > 0.6f) add(Mark.Shape("M${n(x)},${n(y + 3 * s)} l0,${n(10 * s)} M${n(x - 5 * s)},${n(y + 8 * s)} l${n(10 * s)},0", 0xFF0F1B49, 1.2f * s))
    }
    private fun MutableList<Mark>.pine(x: Float, y: Float, s: Float) = add(Mark.Shape("M${n(x)},${n(y - 17 * s)} L${n(x + 5 * s)},${n(y - 8 * s)} L${n(x + 3 * s)},${n(y - 8 * s)} L${n(x + 7 * s)},${n(y)} L${n(x - 7 * s)},${n(y)} L${n(x - 3 * s)},${n(y - 8 * s)} L${n(x - 5 * s)},${n(y - 8 * s)} Z", 0xFF14215A))
    private fun MutableList<Mark>.star(x: Float, y: Float, r: Float, c: Long) {
        val p = StringBuilder(); for (i in 0 until 10) { val a = -PI.toFloat() / 2 + i * PI.toFloat() / 5; val q = if (i % 2 == 0) r else r * 0.48f; p.append(if (i == 0) "M" else " L").append("${n(x + q * cos(a))},${n(y + q * 0.8f * sin(a))}") }
        add(Mark.Shape(p.append(" Z").toString(), c)); add(Mark.Shape(p.toString(), c, 1.4f))
    }
    private fun MutableList<Mark>.flower(x: Float, y: Float, r: Float, c: Long) { for (i in 0 until 6) { val a = i * PI.toFloat() / 3; add(Mark.Dot(x + r * 0.62f * cos(a), y + r * 0.62f * sin(a), r * 0.46f, c)) }; add(Mark.Dot(x, y, r * 0.38f, 0xFFFFF3C4)) }

    /** The striped awning over the Sweet Shop. */
    val awning: Sheet by lazy { Sheet(0f, 0f, W, 30f, Scenery.of(Scene.Sweets, W, H, Scenery.Part.Hem)) }

    // ------------------------------------------------ Picture House

    /** How wide a side curtain hangs. */
    const val CLOTH = 44f

    /** One side curtain, gathered by a gold rope: it hangs full from the rail, narrows to the tie and falls open below. Drawn for the right side. */
    val cloth: Sheet by lazy {
        val l = W - CLOTH - 14; val inner = "M${n(W - CLOTH)},0 C${n(W - CLOTH + 2)},150 ${n(W - 20)},250 ${n(W - 17)},322 C${n(W - 18)},370 ${n(W - CLOTH + 15)},430 ${n(W - CLOTH + 13)},${n(H)} L${n(W)},${n(H)} L${n(W)},0 Z"
        Sheet(l, 0f, CLOTH + 14, H, buildList {
            // Its shadow on the picture, soft and wide.
            for ((d, a) in listOf(12f to 0x14, 9f to 0x1A, 6f to 0x20, 3f to 0x26)) add(Mark.Shape("M${n(W - CLOTH - d)},0 C${n(W - CLOTH + 2 - d)},150 ${n(W - 20 - d)},250 ${n(W - 17 - d)},322 C${n(W - 18 - d)},370 ${n(W - CLOTH + 15 - d)},430 ${n(W - CLOTH + 13 - d)},${n(H)} L${n(W)},${n(H)} L${n(W)},0 Z", a.toLong() shl 24))
            add(Mark.Shape(inner, 0xFF4A1220))
            // The folds run with the edge, close at the tie.
            for (q in 0..3) { val t = q / 4f; val u = t + 0.13f
                fun x(share: Float, wide: Float) = W - wide * (1 - share)
                fun band(a: Float, b: Float) = "M${n(x(a, CLOTH))},0 C${n(x(a, CLOTH - 2))},150 ${n(x(a, 20f))},250 ${n(x(a, 17f))},322 C${n(x(a, 18f))},370 ${n(x(a, CLOTH - 15))},430 ${n(x(a, CLOTH - 13))},${n(H)} L${n(x(b, CLOTH - 13))},${n(H)} C${n(x(b, CLOTH - 15))},430 ${n(x(b, 18f))},370 ${n(x(b, 17f))},322 C${n(x(b, 20f))},250 ${n(x(b, CLOTH - 2))},150 ${n(x(b, CLOTH))},0 Z"
                add(Mark.Shape(band(t + 0.02f, u), 0xFF8E2438)); add(Mark.Shape(band(t + 0.05f, t + 0.10f), 0xFFB9384E)); add(Mark.Shape(band(t + 0.20f, t + 0.25f), 0xFF2A0810)) }
            add(down(0f, H, 0f to 0x59100407, 0.12f to 0x00100407, 0.55f to 0x1A100407, 1f to 0x8C100407, path = inner))
            // The rope and its tassel.
            add(Mark.Shape("M${n(W - 20)},319 Q${n(W - 8)},326 ${n(W + 2)},318", 0xFF9A6A1C, 5f)); add(Mark.Shape("M${n(W - 20)},318 Q${n(W - 8)},325 ${n(W + 2)},317", 0xFFF0C868, 2.6f))
            add(Mark.Shape("M${n(W - 15)},324 L${n(W - 17)},344 M${n(W - 12)},324 L${n(W - 12)},346 M${n(W - 10)},325 L${n(W - 8)},344", 0xFFD9A441, 1.6f)); add(Mark.Dot(W - 12, 324f, 3.4f, 0xFFF0C868))
        })
    }

    // ------------------------------------------------ over a picture

    /**
     * What the big picture on a main page runs into at its foot: the page's own [ground] from [MELT] down, coming up out of
     * nothing. None for a scene whose picture ends on plain dark.
     */
    fun melt(scene: Scene): List<Mark>? = when (scene) {
        Scene.Velvet -> velvet() + listOf(Mark.Glow(W * 0.60f, 330f, 330f, 0x24FFB45C))
        Scene.Horizon -> horizon()
        else -> null
    }
    const val MELT = 236f

    /** Where a big picture meets the road at the top of a main page: half way between its buttons and the first row's name. Among the rows it is gone. */
    const val SKYLINE = 374f

    /** The road under a big picture, from one side of the page to the other. The sun has set behind it: a film has one light, its own. */
    val skyline: Sheet by lazy { Sheet(0f, SKYLINE - 130f, W, H - SKYLINE + 130f, buildList {
        add(down(SKYLINE, H, 0f to 0xFF1B0A33, 0.35f to 0xFF150829, 1f to 0xFF0B051B, path = box(0f, SKYLINE, W, H)))
        road(0.8f, SKYLINE)
    }) }

    /** The sun half set on its road, low on the right of a page of words alone: over a row of cards it would show in slices. */
    val sunset: Sheet by lazy { val x = W * 0.84f; Sheet(SUNSIDE, HORIZON - SUN - 60f, W - SUNSIDE, H - HORIZON + SUN + 60f, buildList {
        add(Mark.Glow(x, HORIZON, 180f, 0x4DFF5CA8)); sun(x, HORIZON, 0.92f)
        add(down(HORIZON, H, 0f to 0xFF1B0A33, 0.4f to 0xFF150829, 1f to 0xFF0B051B, path = box(SUNSIDE, HORIZON, W, H))); road(0.9f)
    }) }
    /** The left edge of that corner: it comes up out of nothing from here to [SUNRISE]. */
    const val SUNSIDE = 600f
    const val SUNRISE = 760f

    // ------------------------------------------------ on a child's film

    /**
     * One large, quiet thing of a child's place, up on the right of a film's own page where the picture is empty: the moon in
     * its clouds, a whale in the light from above, a world with its rings. The jungle keeps its branch, and the Sweet Shop its awning.
     */
    fun guest(scene: Scene): Sheet? = when (scene) {
        Scene.Night -> Sheet(560f, 0f, 400f, 300f, buildList {
            val x = 838f; val y = 106f; val r = 92f
            add(Mark.Glow(x, y, 190f, 0x59FFE9B0))
            add(Mark.Run(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, listOf(0f to 0xFFFFF6D8, 0.6f to 0xFFF6E0A6, 1f to 0xFFD9B878), circle(x, y, r)))
            for ((dx, dy, q) in listOf(Triple(-34f, -26f, 17f), Triple(26f, -44f, 10f), Triple(38f, 14f, 21f), Triple(-22f, 30f, 12f), Triple(-54f, 14f, 8f), Triple(8f, 58f, 9f))) { add(Mark.Shape(circle(x + dx, y + dy, q), 0x38B98F4C)); add(Mark.Shape(circle(x + dx + q * 0.12f, y + dy + q * 0.14f, q * 0.82f), 0x24FFF6D8)) }
            for ((cx, cy, k, c) in listOf(Puff(742f, 178f, 1.5f, 0xE6CFC6F2), Puff(906f, 196f, 1.9f, 0xF2B9AEE8), Puff(818f, 206f, 1.25f, 0xF2DAD3F7))) puff(cx, cy, k, c)
            for ((sx, sy, q) in listOf(Triple(676f, 70f, 5f), Triple(716f, 26f, 3.4f), Triple(642f, 138f, 3f), Triple(944f, 26f, 4f))) spark(sx, sy, q, 0xCCFFF3C4)
        })
        Scene.Sea -> Sheet(480f, 0f, 480f, 340f, buildList {
            for ((i, x) in listOf(700f, 770f, 850f, 930f).withIndex()) add(beam(x, 26f + i * 7, -120f - i * 12, 330f, 0.17f - 0.02f * i, 0xCFF3FF))
            // The whale: a long back, a pale belly with its folds, one fin and the tail lifted.
            val back = "M640,132 C652,92 716,72 782,82 C832,90 866,112 894,104 C906,100 910,84 900,66 C920,70 930,84 928,98 C938,88 948,90 956,99 C946,112 934,120 918,122 C892,146 842,170 782,174 C718,178 650,168 640,132 Z"
            add(down(66f, 178f, 0f to 0xFF6FB9D8, 0.45f to 0xFF3F8DB4, 1f to 0xFF2A6C95, path = back))
            add(Mark.Shape("M644,142 C676,152 726,150 772,140 C800,134 826,138 848,146 C828,162 806,172 782,174 C722,178 656,170 644,142 Z", 0xE6CFEAF3))
            for (k in 0..3) add(Mark.Shape("M${n(662f + k * 10)},${n(150f + k * 5.4f)} C${n(700f + k * 8)},${n(158f + k * 4.4f)} ${n(742f + k * 6)},${n(156f + k * 4f)} ${n(780f + k * 4)},${n(146f + k * 6f)}", 0x662A6C95, 1.3f))
            add(Mark.Shape("M752,144 C762,166 784,190 810,196 C808,176 798,154 784,140 Z", 0xFF357FA8))
            add(Mark.Dot(678f, 128f, 3.6f, 0xFF12364E)); add(Mark.Dot(676.8f, 126.8f, 1.2f, 0xFFFFFFFF))
            add(Mark.Shape("M650,142 C660,146 670,146 678,142", 0xB312364E, 1.6f))
            for ((x, y, q) in listOf(Triple(706f, 60f, 5f), Triple(696f, 42f, 3.6f), Triple(712f, 28f, 6f), Triple(700f, 12f, 4f))) { add(Mark.Shape(circle(x, y, q), 0x99FFFFFF, 1f)); add(Mark.Dot(x - q * 0.3f, y - q * 0.35f, q * 0.26f, 0xCCFFFFFF)) }
        })
        Scene.Space -> Sheet(560f, 0f, 400f, 300f, buildList {
            val x = 824f; val y = 112f; val r = 78f
            fun ring(a: Float, w: Float, c: Long, front: Boolean) { val ax = a * 0.966f; val ay = a * 0.259f
                add(Mark.Shape("M${n(x - ax)},${n(y + ay)} A${n(a)},${n(a * 0.24f)} -15 0,${if (front) 0 else 1} ${n(x + ax)},${n(y - ay)}", c, w)) }
            add(Mark.Glow(x, y, 180f, 0x40FF8A5C))
            ring(136f, 9f, 0xB3E9C9A0, false); ring(120f, 5f, 0x99FFF0D8, false)
            add(Mark.Run(x - r * 0.7f, y - r * 0.7f, x + r * 0.7f, y + r * 0.7f, listOf(0f to 0xFFFFC48A, 0.45f to 0xFFE8795A, 1f to 0xFF6B2C58), circle(x, y, r)))
            for ((k, c) in listOf(-0.42f to 0x33FFF0D8L, -0.05f to 0x2E6B2C58L, 0.34f to 0x33FFD9A8L)) { val yy = y + k * r; val h = sqrt(1f - k * k) * r * 0.985f
                add(Mark.Shape("M${n(x - h)},${n(yy)} C${n(x - h * 0.4f)},${n(yy + 11)} ${n(x + h * 0.4f)},${n(yy + 9)} ${n(x + h)},${n(yy - 6)} L${n(x + h * 0.99f)},${n(yy + 5)} C${n(x + h * 0.4f)},${n(yy + 21)} ${n(x - h * 0.4f)},${n(yy + 23)} ${n(x - h * 0.98f)},${n(yy + 10)} Z", c)) }
            ring(136f, 9f, 0xF2F4DDBB, true); ring(120f, 5f, 0xE6FFF6E6, true)
            add(Mark.Run(676f, 196f, 700f, 220f, listOf(0f to 0xFF9BE8DA, 1f to 0xFF1D5A63), circle(688f, 208f, 13f)))
            for ((sx, sy, q) in listOf(Triple(664f, 74f, 5f), Triple(708f, 30f, 3.4f), Triple(936f, 214f, 4f))) spark(sx, sy, q, 0xCCCFF7FF)
        })
        else -> null
    }
    private data class Puff(val x: Float, val y: Float, val k: Float, val c: Long)
    /** A soft cloud with a flat foot. */
    private fun MutableList<Mark>.puff(x: Float, y: Float, k: Float, c: Long) = add(Mark.Shape("M${n(x - 40 * k)},${n(y)} C${n(x - 54 * k)},${n(y)} ${n(x - 54 * k)},${n(y - 19 * k)} ${n(x - 36 * k)},${n(y - 18 * k)} C${n(x - 34 * k)},${n(y - 36 * k)} ${n(x - 8 * k)},${n(y - 40 * k)} ${n(x - 1 * k)},${n(y - 25 * k)} C${n(x + 12 * k)},${n(y - 35 * k)} ${n(x + 30 * k)},${n(y - 28 * k)} ${n(x + 30 * k)},${n(y - 15 * k)} C${n(x + 46 * k)},${n(y - 16 * k)} ${n(x + 48 * k)},${n(y)} ${n(x + 36 * k)},${n(y)} Z", c))

    // ------------------------------------------------ at the foot of a film's own page

    /** What a film's own page keeps of the place, low on its right, for a child: the hill, the sand, the edge of the world, the leaves. */
    fun edge(scene: Scene): Sheet? = when (scene) {
        Scene.Night, Scene.Sea, Scene.Space, Scene.Jungle -> front(scene)
        else -> null
    }
}
