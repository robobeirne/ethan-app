package app.aurora.tv.ui.player

import android.app.Activity
import android.os.Build
import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Switches the TV to a display mode that suits the video: the film's own
 * frame rate (or a whole multiple of it), and with [withResolution] its
 * resolution too. The player asks before the stream starts, so the TV
 * resyncs once, on a black screen.
 */
object DisplayMatch {
    /** A display mode, reduced to what the choice needs. */
    data class Mode(val id: Int, val height: Int, val hz: Float)

    /** Within 0.05 % of a multiple counts as exact: 23.976 matches 23.976 and 47.952, never 24. */
    private const val EXACT = 0.0005f
    /** Within 0.2 % plays with one repeated frame every few minutes: 24 Hz for 23.976. Better than 3:2 at 60 Hz. */
    private const val NEAR = 0.002f

    /**
     * The mode to ask for, or null when the current one already fits or none does.
     * Exact multiples win, the smallest multiple first; a near rate wins over none.
     */
    fun pick(modes: List<Mode>, current: Mode, fps: Float, videoHeight: Int?, withResolution: Boolean): Mode? {
        if (fps <= 0f) return null
        val wantH = if (withResolution && videoHeight != null) targetHeight(videoHeight, modes) else current.height
        val sameSize = modes.filter { it.height == wantH }.ifEmpty { modes.filter { it.height == current.height } }
        fun fit(m: Mode, tolerance: Float): Int? {
            for (k in 1..5) if (abs(m.hz - fps * k) / (fps * k) <= tolerance) return k
            return null
        }
        // The TV already shows every frame evenly (60 Hz for 30 fps): no switch, no blink.
        if (current.height == wantH && fit(current, EXACT) != null) return null
        val best = sameSize.mapNotNull { m -> fit(m, EXACT)?.let { m to it } }.minByOrNull { it.second }?.first
            ?: sameSize.mapNotNull { m -> fit(m, NEAR)?.let { k -> m to abs(m.hz - fps * k) } }.minByOrNull { it.second }?.first
            ?: return null
        return if (best.id == current.id) null else best
    }

    /** The smallest mode height that holds the video, or the tallest the TV has. */
    private fun targetHeight(h: Int, modes: List<Mode>): Int {
        val heights = modes.map { it.height }.distinct().sorted()
        return heights.firstOrNull { it >= h - 8 } ?: heights.lastOrNull() ?: h
    }

    @Suppress("DEPRECATION")
    private fun display(a: Activity): Display? = if (Build.VERSION.SDK_INT >= 30) a.display else a.windowManager.defaultDisplay

    private fun Display.Mode.small() = Mode(modeId, physicalHeight, refreshRate)

    /** Asks for the best mode; returns a short label such as "2160p 23.976 Hz" when it switched. */
    fun apply(a: Activity, fps: Float, videoHeight: Int?, withResolution: Boolean): String? {
        val d = display(a) ?: return null
        val m = pick(d.supportedModes.map { it.small() }, d.mode.small(), fps, videoHeight, withResolution) ?: return null
        val lp = a.window.attributes
        if (lp.preferredDisplayModeId == m.id) return null
        lp.preferredDisplayModeId = m.id
        a.window.attributes = lp
        val hz = (m.hz * 1000).roundToInt() / 1000.0
        return "${m.height}p $hz Hz"
    }

    fun restore(a: Activity) {
        val lp = a.window.attributes
        if (lp.preferredDisplayModeId != 0) { lp.preferredDisplayModeId = 0; a.window.attributes = lp }
    }
}
