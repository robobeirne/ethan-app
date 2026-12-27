package app.aurora.tv

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window

/**
 * How fast the app runs on the device in hand, measured by the app as it is used. Nothing here
 * leaves the device. Settings, Updates & Profile, Speed on this Fire TV shows the numbers beside
 * the only bars Amazon has published for a Fire TV app.
 *
 * Every time is in milliseconds on the uptime clock, the clock key events and frames carry.
 */
object Pulse {
    /** Amazon's published bars for a Fire TV app (Vega, Measure app KPIs). */
    const val FIRST_FRAME_BAR = 1500L
    const val HOME_READY_BAR = 8000L
    const val KEY_BAR = 100L
    const val FLUID_BAR = 99.0
    const val MEMORY_BAR = 400L

    /** The last [size] values, oldest overwritten first. */
    class Ring(private val size: Int) {
        private val a = LongArray(size)
        var count = 0L; private set
        fun add(v: Long) { a[(count % size).toInt()] = v; count++ }
        fun values(): LongArray = a.copyOf(minOf(count, size.toLong()).toInt())
        fun clear() { count = 0 }
    }

    /** The value [p] of the way up the sorted list, 0.5 for the median. Null for an empty list. */
    fun percentile(values: LongArray, p: Double): Long? {
        if (values.isEmpty()) return null
        val s = values.sortedArray()
        return s[((s.size - 1) * p.coerceIn(0.0, 1.0)).let { Math.round(it).toInt() }]
    }

    enum class Verdict(val word: String) { Meets("Meets the bar"), Near("Near the bar"), Misses("Misses the bar"), Unknown("Not measured yet") }

    /** A time against its bar: within it, within half as much again, or beyond. */
    fun verdict(value: Long?, bar: Long): Verdict = when {
        value == null -> Verdict.Unknown
        value <= bar -> Verdict.Meets
        value <= bar * 3 / 2 -> Verdict.Near
        else -> Verdict.Misses
    }

    /** Frames on time, in percent, against a bar where more is better. */
    fun fluidVerdict(percent: Double?): Verdict = when {
        percent == null -> Verdict.Unknown
        percent >= FLUID_BAR -> Verdict.Meets
        percent >= 97.0 -> Verdict.Near
        else -> Verdict.Misses
    }

    @Volatile var clock: () -> Long = SystemClock::uptimeMillis
    @Volatile private var born = 0L
    @Volatile var firstFrameMs: Long? = null; private set
    @Volatile var homeReadyMs: Long? = null; private set
    @Volatile var firstPictureMs: Long? = null; private set
    private var playAsked = 0L
    private var pendingKey = 0L
    private val keys = Ring(200)
    private var frames = 0L
    private var late = 0L
    private var watching = false
    private var turnFrom = 0L
    private var turnUntil = 0L
    private var turns = 0L
    private var turnFrames = 0L
    private var turnLate = 0L

    /** The stages of a frame, as the system times them, in words for the speed page. */
    val STAGES = listOf("Waiting for the app", "Building the page", "Drawing", "Handing pictures over", "The graphics chip")
    /** Frames of one page: how many, how many late. */
    class Tally { var frames = 0L; var late = 0L }
    private val pages = HashMap<String, Tally>()
    private val stages = LongArray(STAGES.size)
    /** The page in view, as the speed page names it. */
    @Volatile var page = ""

    /** The process began at [startedAt]. Called once, from the application. */
    fun born(startedAt: Long) { if (born == 0L) born = startedAt }

    /** The first frame reached the screen. */
    fun firstFrame() { if (firstFrameMs == null && born > 0) firstFrameMs = clock() - born }

    /** Home shows its rows. Only the first time counts: that is the cold start. */
    fun homeReady() { if (homeReadyMs == null && born > 0) homeReadyMs = clock() - born }

    /** A D-pad key went down at [eventTime]. The next frame answers it. */
    @Synchronized fun key(eventTime: Long) { pendingKey = eventTime }

    /**
     * A frame was drawn: it began at [vsync], took [total] to reach the screen's queue and had
     * [deadline] to do so. The first frame begun after a key press is the answer to that press.
     * An answer later than a second is no answer: the press changed nothing on screen.
     */
    @Synchronized fun frame(vsync: Long, total: Double, deadline: Double, parts: DoubleArray? = null) {
        frames++
        val tally = pages.getOrPut(page) { Tally() }
        tally.frames++
        if (total > deadline) {
            late++; tally.late++
            // The stage that took longest is the one to work on.
            parts?.takeIf { it.size == stages.size }?.let { p -> stages[p.indices.maxBy { p[it] }]++ }
        }
        if (turns > 0 && vsync in turnFrom..turnUntil) { turnFrames++; if (total > deadline) turnLate++ }
        val k = pendingKey
        if (k > 0 && vsync + 1 >= k) {
            val took = Math.round(vsync + total - k)
            if (took in 0..1000) keys.add(took)
            pendingKey = 0
        }
    }

    /** One page began to open from another and moves for [ms]. Frames begun until then are that page turn's. */
    @Synchronized fun pageTurn(ms: Long) { turns++; turnFrom = clock(); turnUntil = turnFrom + ms }

    /** Play was pressed: the clock for the first picture starts. */
    fun playAsked(): Long { playAsked = clock(); return playAsked }

    /** The first picture of the film showed. */
    fun firstPicture() { if (playAsked > 0) { firstPictureMs = clock() - playAsked; playAsked = 0 } }

    class Report(
        val firstFrameMs: Long?, val homeReadyMs: Long?, val keyMedianMs: Long?, val keySlowMs: Long?, val keyCount: Long,
        val fluidPercent: Double?, val frames: Long, val firstPictureMs: Long?, val memoryMb: Long?,
        val turnPercent: Double? = null, val turns: Long = 0, val turnFrames: Long = 0,
        /** Share of frames on time by page, the worst first, for pages with frames enough to tell. */
        val pages: List<Pair<String, Double>> = emptyList(),
        /** Share of the late frames by the stage that held them up, the largest first. */
        val stages: List<Pair<String, Double>> = emptyList(),
    )

    @Synchronized fun report(memoryMb: Long? = null): Report {
        val k = keys.values()
        return Report(firstFrameMs, homeReadyMs, percentile(k, 0.5), percentile(k, 0.95), keys.count,
            if (frames >= 120) 100.0 * (frames - late) / frames else null, frames, firstPictureMs, memoryMb,
            if (turnFrames >= 40) 100.0 * (turnFrames - turnLate) / turnFrames else null, turns, turnFrames,
            pages.filter { it.key.isNotEmpty() && it.value.frames >= 120 }.map { it.key to 100.0 * (it.value.frames - it.value.late) / it.value.frames }.sortedBy { it.second },
            stages.sum().let { all -> if (all < 20) emptyList() else STAGES.mapIndexed { i, n -> n to 100.0 * stages[i] / all }.filter { it.second > 0 }.sortedByDescending { it.second } })
    }

    /** One line of the speed page: what was timed, the number, and how it stands against the bar. */
    class Line(val title: String, val help: String, val value: String, val verdict: Verdict)

    private fun secs(ms: Long) = if (ms < 10_000) "%.1f s".format(java.util.Locale.ENGLISH, ms / 1000.0) else "${ms / 1000} s"
    private fun said(value: String?, v: Verdict) = if (value == null) v.word else "$value · ${v.word}"

    /** The report as the speed page prints it, one line per bar. */
    fun lines(r: Report): List<Line> = listOf(
        verdict(r.firstFrameMs, FIRST_FRAME_BAR).let { v ->
            Line("Start to first picture", "From the press that opens the app to the first thing on screen. Amazon’s bar: under 1.5 seconds.", said(r.firstFrameMs?.let(::secs), v), v)
        },
        verdict(r.homeReadyMs, HOME_READY_BAR).let { v ->
            Line("Start to Home", "From the same press to Home with its rows. Amazon’s bar: under 8 seconds.", said(r.homeReadyMs?.let(::secs), v), v)
        },
        verdict(r.keyMedianMs, KEY_BAR).let { v ->
            Line("Key press to screen", "From a press on the remote to the frame that answers it" +
                (if (r.keyCount > 0) ", over your last ${minOf(r.keyCount, 200)} presses. The slowest one in twenty took ${r.keySlowMs} ms" else "") + ". Amazon’s bar: under 100 ms.",
                said(r.keyMedianMs?.let { "$it ms" }, v), v)
        },
        fluidVerdict(r.fluidPercent).let { v ->
            Line("Frames on time", "The share of frames drawn within the screen’s own beat" + (if (r.frames > 0) ", over ${r.frames} frames" else "") + ". Amazon’s bar: over 99%.",
                said(r.fluidPercent?.let { "%.1f%%".format(java.util.Locale.ENGLISH, it) }, v), v)
        },
        fluidVerdict(r.turnPercent).let { v ->
            Line("Page turns", "Frames on time while one page opens from another" + (if (r.turns > 0) ", over ${r.turns} page turns" else "") +
                ". The same bar: over 99%. " + (if (app.aurora.tv.ui.nav.Lift.strained) "This device missed it by a wide margin, so pages change with a short fade until it keeps up again."
                    else "If this misses, switch Pages open from the card off in Settings, Appearance, Navigation & Cards. Pages then fade."),
                if (r.turnPercent == null) "Open a few titles first" else said("%.1f%%".format(java.util.Locale.ENGLISH, r.turnPercent), v), v)
        },
        verdict(r.memoryMb, MEMORY_BAR).let { v ->
            Line("Memory", "What the app holds now, artwork included. Amazon’s bar: under 400 MiB.", said(r.memoryMb?.let { "$it MiB" }, v), v)
        },
        Line("Play to picture", "From Play to the first picture of the last title you started. Amazon publishes no bar for this. Under 2 seconds feels instant.",
            r.firstPictureMs?.let(::secs) ?: "Play something first", if (r.firstPictureMs == null) Verdict.Unknown else verdict(r.firstPictureMs, 2000)),
    ) + listOfNotNull(
        // Only with something to tell: which page to work on, and which part of its frames.
        r.pages.firstOrNull()?.let { (n, p) ->
            Line("Slowest page", "Frames on time, page by page: " + r.pages.take(5).joinToString(", ") { "${it.first} ${share(it.second)}" } + ".", "$n · ${share(p)}", fluidVerdict(p))
        },
        r.stages.firstOrNull()?.let { (n, p) ->
            Line("What makes frames late", "The part of the work that took longest, over all late frames: " + r.stages.joinToString(", ") { "${it.first.replaceFirstChar(Char::lowercase)} ${share(it.second)}" } + ".", "$n · ${share(p)}", Verdict.Unknown)
        },
    )
    private fun share(p: Double) = "%.0f%%".format(java.util.Locale.ENGLISH, kotlin.math.floor(p))

    /** Forgets every number. A test starts clean with this. */
    @Synchronized fun reset() {
        born = 0; firstFrameMs = null; homeReadyMs = null; firstPictureMs = null; playAsked = 0; pendingKey = 0; keys.clear(); frames = 0; late = 0
        turnFrom = 0; turnUntil = 0; turns = 0; turnFrames = 0; turnLate = 0
        pages.clear(); stages.fill(0); page = ""
    }

    /** Listens to the window's own frame timings. The system calls back on a thread of ours, once per frame drawn. */
    fun watch(window: Window) {
        if (watching || Build.VERSION.SDK_INT < 24) return
        watching = true
        runCatching {
            val thread = HandlerThread("pulse").apply { start() }
            val budget = 1000.0 / (runCatching { window.windowManager.defaultDisplay.refreshRate }.getOrNull()?.takeIf { it >= 23f } ?: 60f)
            window.addOnFrameMetricsAvailableListener({ _, m, _ ->
                val total = m.getMetric(FrameMetrics.TOTAL_DURATION) / 1e6
                val deadline = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE) / 1e6 else budget
                val vsync = if (Build.VERSION.SDK_INT >= 26) m.getMetric(FrameMetrics.VSYNC_TIMESTAMP) / 1_000_000L else (clock() - total).toLong()
                fun ms(id: Int) = m.getMetric(id).coerceAtLeast(0) / 1e6
                frame(vsync, total, deadline.takeIf { it > 0 } ?: budget, doubleArrayOf(
                    ms(FrameMetrics.UNKNOWN_DELAY_DURATION) + ms(FrameMetrics.INPUT_HANDLING_DURATION),
                    ms(FrameMetrics.ANIMATION_DURATION) + ms(FrameMetrics.LAYOUT_MEASURE_DURATION),
                    ms(FrameMetrics.DRAW_DURATION), ms(FrameMetrics.SYNC_DURATION),
                    ms(FrameMetrics.COMMAND_ISSUE_DURATION) + ms(FrameMetrics.SWAP_BUFFERS_DURATION),
                ))
            }, Handler(thread.looper))
        }
    }

    /** This process's memory in MiB, as the system counts it against the app. */
    fun memoryMb(): Long? = runCatching { android.os.Debug.getPss() / 1024 }.getOrNull()?.takeIf { it > 0 }
}
