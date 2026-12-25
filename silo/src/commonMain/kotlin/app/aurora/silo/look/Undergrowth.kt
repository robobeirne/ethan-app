package app.aurora.silo.look

/**
 * The floor of the jungle, for a page that ends before its window does: two rises of moss, a fan of leaves in the left corner
 * that answers the one at the right, ferns, and a family of toadstools. Drawn for a page [of] so many dp wide and high.
 */
object Undergrowth {
    fun of(w: Float, h: Float): List<Mark> = with(Scenery) {
        buildList {
            val s = minOf(w, h) / 411f
            fun moss(top: Float, bow: Float, a: Long, b: Long) = add(Mark.Run(0f, h - top * s - bow * s, 0f, h, listOf(0f to a, 1f to b),
                "M0,${h - top * s} C${w * 0.25f},${h - (top + bow) * s} ${w * 0.60f},${h - (top + bow * 0.2f) * s} $w,${h - (top - bow * 0.5f) * s} L$w,$h L0,$h Z"))
            // Light falls through the leaves onto the clearing.
            add(Mark.Glow(w * 0.46f, h - 70 * s, 190 * s, 0x33D9FF9A))
            moss(74f, 34f, 0xE61A6B45, 0xE60D4430)
            leaf(-6 * s, h - 26 * s, 170 * s, -1.02f, 0xFF145C3C, 0xFF19694A); leaf(-8 * s, h - 10 * s, 150 * s, -0.36f, 0xFF145C3C, 0xFF19694A); leaf(-8 * s, h - 16 * s, 166 * s, -0.68f, 0xFF1F8F58, 0xFF27A366)
            moss(36f, 22f, 0xFF23855A, 0xFF115039)
            // Ferns between the two fans.
            for ((x, z) in listOf(0.40f to 1f, 0.66f to 0.8f)) for ((i, t) in listOf(-2.5f, -2.05f, -1.57f, -1.09f, -0.64f).withIndex())
                leaf(w * x, h - 26 * s, (if (i == 2) 62f else 50f) * z * s, t, 0xFF1F8F58, if (i % 2 == 0) 0xFF34B673 else 0xFF27A366)
            stool(w * 0.515f, h - 24 * s, 1.0f * s, 0xFFFF6F59); stool(w * 0.565f, h - 18 * s, 0.68f * s, 0xFFFFB03B); stool(w * 0.475f, h - 15 * s, 0.52f * s, 0xFFFF8FB0)
        }
    }

    /** A toadstool that stands at ([x],[y]): a cream stalk, a round cap with a lit side and four spots. */
    private fun MutableList<Mark>.stool(x: Float, y: Float, s: Float, cap: Long) {
        add(Mark.Shape("M${x - 7 * s},${y - 30 * s} C${x - 6 * s},${y - 12 * s} ${x - 11 * s},${y - 4 * s} ${x - 10 * s},$y Q$x,${y + 5 * s} ${x + 10 * s},$y C${x + 11 * s},${y - 4 * s} ${x + 6 * s},${y - 12 * s} ${x + 7 * s},${y - 30 * s} Z", 0xFFFFF1D6))
        add(Mark.Shape("M${x - 26 * s},${y - 27 * s} C${x - 26 * s},${y - 64 * s} ${x + 26 * s},${y - 64 * s} ${x + 26 * s},${y - 27 * s} Q$x,${y - 19 * s} ${x - 26 * s},${y - 27 * s} Z", cap))
        add(Mark.Shape("M${x - 19 * s},${y - 35 * s} C${x - 17 * s},${y - 49 * s} ${x - 8 * s},${y - 53 * s} ${x - 2 * s},${y - 53 * s} C${x - 9 * s},${y - 48 * s} ${x - 13 * s},${y - 42 * s} ${x - 14 * s},${y - 34 * s} Z", 0x59FFFFFF))
        for ((dx, dy, r) in listOf(Triple(3f, -44f, 4.6f), Triple(15f, -35f, 3.6f), Triple(-6f, -33f, 3.4f), Triple(-17f, -30f, 2.2f))) add(Mark.Dot(x + dx * s, y + dy * s, r * s, 0xF2FFFFFF))
    }
}
