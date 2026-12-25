package app.aurora.touch

import coil3.BitmapImage

actual fun samplesOf(image: coil3.Image, w: Int, h: Int): IntArray? {
    val b = (image as? BitmapImage)?.bitmap ?: return null
    if (b.width <= 0 || b.height <= 0) return null
    return IntArray(w * h) { i -> b.getColor((b.width * (2 * (i % w) + 1)) / (2 * w), (b.height * (2 * (i / w) + 1)) / (2 * h)) }
}
