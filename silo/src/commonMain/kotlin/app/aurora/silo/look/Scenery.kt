package app.aurora.silo.look

/**
 * The pictures behind the looks: one lying for a wide page, one upright for a tall one, and the same files for every screen.
 *
 * Words come first. What a picture has to show stands at the top right, and the rest of it is calm: the page's left side, its
 * middle and its foot, where the cards are.
 */
object Scenery {
    /** The name of the picture [scene] is, without its ending. The upright one has "_tall" after it. Classic has none: it is black, and the film is all there is. */
    fun picture(scene: Scene): String? = when (scene) {
        Scene.Plain -> null
        Scene.Aurora -> "aurora"; Scene.Paper -> "daylight"; Scene.Velvet -> "house"; Scene.Blinds -> "noir"; Scene.Horizon -> "neon"
        Scene.Night -> "night"; Scene.Sea -> "sea"; Scene.Space -> "space"; Scene.Jungle -> "jungle"; Scene.Sweets -> "sweets"
        Scene.Concert -> "concert"; Scene.Pitch -> "pitch"; Scene.Blocks -> "blocks"; Scene.City -> "city"
    }

    /**
     * The part of a picture [pw] by [ph] that fills a page [w] by [h]: left, top, width and height in the picture's own measure.
     * It is never stretched. What must go goes from the calm side, at the left. On a page taller than the picture, a phone's, it comes
     * closer, so what it shows stands high, over the first card.
     */
    fun crop(pw: Int, ph: Int, w: Int, h: Int): IntArray {
        val near = if (h * pw > w * ph && h > w) 0.84f else 1f
        val fit = minOf(pw / w.toFloat(), ph / h.toFloat()) * near
        val cw = (w * fit).toInt().coerceIn(1, pw); val ch = (h * fit).toInt().coerceIn(1, ph)
        return intArrayOf(((pw - cw) * 0.94f).toInt(), ((ph - ch) * if (near < 1f) 0.8f else 0.22f).toInt(), cw, ch)
    }
}
