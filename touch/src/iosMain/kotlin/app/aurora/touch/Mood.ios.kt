package app.aurora.touch

import androidx.compose.ui.graphics.Color
import coil3.BitmapImage

actual fun moodOf(image: coil3.Image): Color? {
    val b = (image as? BitmapImage)?.bitmap ?: return null
    val w = b.width; val h = b.height
    if (w <= 0 || h <= 0) return null
    var r = 0L; var g = 0L; var bl = 0L; var n = 0
    for (i in 0 until 8) for (j in 0 until 8) {
        val c = b.getColor((w * (2 * i + 1)) / 16, (h * (2 * j + 1)) / 16)
        r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; bl += c and 0xFF; n++
    }
    return Color((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
}
