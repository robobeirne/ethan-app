package app.ethan.tv.ui.player

/**
 * Whether libass loaded on this device. Styled ASS and SSA subtitles render
 * through it; without it Silo converts them to plain text or burns them in.
 */
object AssSupport {
    val available: Boolean by lazy {
        runCatching { Class.forName("io.github.peerless2012.ass.media.AssHandler"); true }.getOrDefault(false)
    }
}
