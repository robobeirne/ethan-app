package app.ethan.tv.ui.player

import android.app.Activity
import android.os.Build
import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Switches the TV to a display mode that suits the video: the film's own
 * frame rate (or a whole multiple of it), and with [withResolution] its
 * resolution too. Fire TV applies the request while the player window is up.
 */
object DisplayMatch {
    /** The mode to ask for, or null when the current one already fits or none does. */
    fun pick(modes: List<Display.Mode>, current: Display.Mode, fps: Float, videoHeight: Int?, withResolution: Boolean): Display.Mode? {
        if (fps <= 0f) return null
        val wantH = if (withResolution && videoHeight != null) targetHeight(videoHeight) else current.physicalHeight
        val sameSize = modes.filter { it.physicalHeight == wantH }.ifEmpty { modes.filter { it.physicalHeight == current.physicalHeight } }
        fun fits(m: Display.Mode): Int? {
            // 23.976 fits 23.976, 47.952 and 119.88; 25 fits 50 and 100. Smaller multiples first.
            for (k in 1..5) if (abs(m.refreshRate - fps * k) < 0.05f * k) return k
            return null
        }
        val best = sameSize.mapNotNull { m -> fits(m)?.let { m to it } }.minByOrNull { it.second }?.first ?: return null
        return if (best.modeId == current.modeId) null else best
    }

    private fun targetHeight(h: Int) = when {
        h > 1440 -> 2160
        h > 1080 -> 1440
        h > 720 -> 1080
        else -> 720
    }

    @Suppress("DEPRECATION")
    private fun display(a: Activity): Display? = if (Build.VERSION.SDK_INT >= 30) a.display else a.windowManager.defaultDisplay

    /** Asks for the best mode; returns a short label such as "23.976 Hz" when it switched. */
    fun apply(a: Activity, fps: Float, videoHeight: Int?, withResolution: Boolean): String? {
        val d = display(a) ?: return null
        val m = pick(d.supportedModes.toList(), d.mode, fps, videoHeight, withResolution) ?: return null
        val lp = a.window.attributes
        lp.preferredDisplayModeId = m.modeId
        a.window.attributes = lp
        val hz = (m.refreshRate * 1000).roundToInt() / 1000.0
        return "${m.physicalHeight}p ${hz} Hz"
    }

    fun restore(a: Activity) {
        val lp = a.window.attributes
        if (lp.preferredDisplayModeId != 0) { lp.preferredDisplayModeId = 0; a.window.attributes = lp }
    }
}
