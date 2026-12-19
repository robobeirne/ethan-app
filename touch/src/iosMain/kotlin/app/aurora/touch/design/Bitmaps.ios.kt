package app.aurora.touch.design

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo

actual fun bitmapOf(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    // Skia wants premultiplied BGRA bytes; the pixels come as ARGB ints.
    val bytes = ByteArray(width * height * 4)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = (p ushr 24) and 0xFF
        val r = ((p ushr 16) and 0xFF) * a / 255
        val g = ((p ushr 8) and 0xFF) * a / 255
        val b = (p and 0xFF) * a / 255
        bytes[i * 4] = b.toByte(); bytes[i * 4 + 1] = g.toByte(); bytes[i * 4 + 2] = r.toByte(); bytes[i * 4 + 3] = a.toByte()
    }
    val bmp = Bitmap()
    bmp.allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL))
    bmp.installPixels(bytes)
    return bmp.asComposeImageBitmap()
}
