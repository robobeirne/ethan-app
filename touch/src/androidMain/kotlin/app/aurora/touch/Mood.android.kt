package app.aurora.touch

import coil3.BitmapImage

actual fun samplesOf(image: coil3.Image, w: Int, h: Int): IntArray? {
    val kept = (image as? BitmapImage)?.bitmap ?: return null
    // A picture held by the graphics chip cannot be read where it lies.
    val b = if (kept.config == android.graphics.Bitmap.Config.HARDWARE) kept.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return null else kept
    if (b.width <= 0 || b.height <= 0) return null
    return IntArray(w * h) { i -> b.getPixel((b.width * (2 * (i % w) + 1)) / (2 * w), (b.height * (2 * (i / w) + 1)) / (2 * h)) }.also { if (b !== kept) b.recycle() }
}
