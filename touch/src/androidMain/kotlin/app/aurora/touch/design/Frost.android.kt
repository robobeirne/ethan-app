package app.aurora.touch.design

/** Android's own emulator draws in software. A live blur over a whole page is more than it bears: the emulator itself ends. A phone has a graphics chip for it. */
private val drawsInSoftware = android.os.Build.HARDWARE in setOf("ranchu", "goldfish")

actual val canFrost: Boolean = android.os.Build.VERSION.SDK_INT >= 31 && !drawsInSoftware
