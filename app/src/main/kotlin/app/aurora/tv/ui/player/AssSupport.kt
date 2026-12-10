package app.aurora.tv.ui.player

/**
 * Whether libass loads on this device. Styled ASS and SSA subtitles render
 * through it; without it Silo converts them to plain text or burns them in.
 * Checked by loading the native library, so Silo is never told a capability
 * the device lacks.
 */
object AssSupport {
    val available: Boolean by lazy {
        runCatching {
            Class.forName("io.github.peerless2012.ass.media.AssHandler")
            System.loadLibrary("asskt")
            true
        }.getOrDefault(false)
    }
}
