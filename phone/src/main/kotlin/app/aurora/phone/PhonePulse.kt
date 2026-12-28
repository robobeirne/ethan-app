package app.aurora.phone

import android.app.Activity
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import app.aurora.touch.SpeedLine
import java.util.Locale

/**
 * How fast the app runs on the phone or tablet in hand, measured as it is used. Settings, Speed shows it. The numbers
 * stay on the device. The TV app keeps the same kind of book in its own Pulse.
 */
object PhonePulse {
    /** Google calls a cold start of five seconds or more excessive. Under two feels quick. */
    const val START_GOOD = 2_000L
    const val START_BAD = 5_000L
    const val FRAMES_GOOD = 99.0
    const val FRAMES_NEAR = 97.0
    const val PICTURE_GOOD = 2_000L
    const val PICTURE_BAD = 5_000L
    /** Fewer frames than this say nothing yet. */
    const val ENOUGH = 120

    @Volatile var clock: () -> Long = SystemClock::uptimeMillis
    private var born = 0L
    private var askedAt = 0L
    private var follows = false
    private var frames = 0L
    private var late = 0L
    @Volatile var startMs: Long? = null; private set
    /** From the tap on Play to the first picture of the title started last. */
    @Volatile var pictureMs: Long? = null; private set
    /** The same between two episodes, where the second began from the first. */
    @Volatile var nextMs: Long? = null; private set
    /** What the line brought while the last film loaded. */
    @Volatile var lineKbps: Int? = null
    private var thread: HandlerThread? = null

    /** The process began at [at]. Called once, by the application. */
    @Synchronized fun born(at: Long) { if (born == 0L) born = at }

    /** A film was asked for. [next]: it follows the one before it. */
    @Synchronized fun asked(next: Boolean) { askedAt = clock(); follows = next }

    @Synchronized fun picture() {
        if (askedAt == 0L) return
        val took = clock() - askedAt
        askedAt = 0L
        if (follows) nextMs = took else pictureMs = took
    }

    /** The start was given up, or failed: it is no measure of anything. */
    @Synchronized fun nothing() { askedAt = 0L }

    @Synchronized fun frame(tookMs: Double, hadMs: Double, first: Boolean) {
        if (startMs == null && born > 0) startMs = clock() - born
        // The first frame of a window builds the whole page: it belongs to the start, not to how the app moves.
        if (first) return
        frames++
        if (tookMs > hadMs) late++
    }

    /** Listens to [a]'s own frame timings. The system calls back on a thread of ours, once for each frame drawn. */
    fun watch(a: Activity) {
        val h = Handler((thread ?: HandlerThread("pulse").apply { start() }.also { thread = it }).looper)
        @Suppress("DEPRECATION") val rate = runCatching { a.windowManager.defaultDisplay.refreshRate }.getOrNull()?.takeIf { it >= 23f } ?: 60f
        runCatching {
            a.window.addOnFrameMetricsAvailableListener({ _, m, _ ->
                val had = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE) / 1e6 else 0.0
                frame(m.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6, had.takeIf { it > 0 } ?: (1000.0 / rate), m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L)
            }, h)
        }
    }

    private fun secs(ms: Long) = String.format(Locale.ENGLISH, "%.1f s", ms / 1000.0)
    private fun word(ms: Long, good: Long, bad: Long) = when { ms < good -> "Good"; ms < bad -> "Fair"; else -> "Slow" }

    /** The page, line by line. */
    @Synchronized fun lines(memoryMb: Long?): List<SpeedLine> {
        val share = if (frames >= ENOUGH) 100.0 * (frames - late) / frames else null
        return listOf(
            SpeedLine("App start", "From tap to first page. Under 2 seconds is good, 5 is slow.", startMs?.let { "${secs(it)}, ${word(it, START_GOOD, START_BAD)}" } ?: "Not measured"),
            SpeedLine("Movement", "Pictures drawn in time while pages move. 99% is good.",
                share?.let { String.format(Locale.ENGLISH, "%.1f%%, ", kotlin.math.floor(it * 10) / 10) + when { it >= FRAMES_GOOD -> "Good"; it >= FRAMES_NEAR -> "Fair"; else -> "Slow" } } ?: "Scroll a little first"),
            SpeedLine("Play to picture", "From Play to the first picture of the last title you started.", pictureMs?.let { "${secs(it)}, ${word(it, PICTURE_GOOD, PICTURE_BAD)}" } ?: "Play something first"),
            SpeedLine("Between episodes", "From the end of one episode to the first picture of the next.", nextMs?.let { "${secs(it)}, ${word(it, PICTURE_GOOD, PICTURE_BAD)}" } ?: "Not measured"),
            SpeedLine("Your connection", "What came in from your server while the last film loaded.", lineKbps?.let { String.format(Locale.ENGLISH, "%.0f Mbps", it / 1000.0) } ?: "Play something first"),
            SpeedLine("Memory", "What the app holds now, pictures included.", memoryMb?.let { "$it MB" } ?: "Not measured"),
        )
    }

    fun memoryMb(): Long? = runCatching { android.os.Debug.getPss() / 1024 }.getOrNull()?.takeIf { it > 0 }

    /** Forgets every number, for tests. */
    @Synchronized fun reset() { born = 0; askedAt = 0; follows = false; frames = 0; late = 0; startMs = null; pictureMs = null; nextMs = null; lineKbps = null }
}
