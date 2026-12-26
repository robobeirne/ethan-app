package app.aurora.phone

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.math.roundToInt

/**
 * Looks at the app's screens from inside its own process, in one turn of the main thread.
 *
 * UI Automator asks the app for each part of the screen in turn, and each question waits behind a frame. On a busy
 * emulator one search took twelve seconds, and a notice that stands for seven came and went inside it. What leaves by
 * itself is looked for here. The words are those a screen reader is given, of parts that are placed and inside a shown window.
 */
object Sight {
    /** Where [text] stands on the screen, in the words or the description of a part, or null. Runs on the main thread. */
    fun of(text: String): Rect? = roots().firstNotNullOfOrNull { (view, root) ->
        val at = IntArray(2).also(view::getLocationOnScreen)
        root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .filter { text in it.words() && it.layoutInfo.isPlaced && it.boundsInRoot.run { width > 0 && height > 0 } }
            .minByOrNull { it.boundsInRoot.run { width * height } }
            ?.boundsInRoot?.run { Rect(at[0] + left.roundToInt(), at[1] + top.roundToInt(), at[0] + right.roundToInt(), at[1] + bottom.roundToInt()) }
    }

    /** True when a window of the app takes the touches, and no dialog of the system lies on it. */
    fun inFront(): Boolean = roots().any { it.first.hasWindowFocus() }

    private fun SemanticsNode.words(): String =
        (config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()).joinToString("\n")

    /** The Compose screens in shown windows, the top window first. */
    private fun roots(): List<Pair<View, RootForTest>> = WindowInspector.getGlobalWindowViews().reversed().flatMap(::within)

    private fun within(view: View): List<Pair<View, RootForTest>> = when {
        !view.isShown || view.windowVisibility != View.VISIBLE -> emptyList()
        view is RootForTest -> listOf(view to view)
        view is ViewGroup -> (0 until view.childCount).flatMap { within(view.getChildAt(it)) }
        else -> emptyList()
    }
}

/** Waits up to [ms] for [text], which leaves by itself after a few seconds. */
fun Driver.glimpse(text: String, ms: Long = 20_000) { look(text, ms) }

/** Taps [text], which leaves by itself after a few seconds, once it stands still. */
fun Driver.tapGlimpsed(text: String, ms: Long = 20_000) {
    val until = System.currentTimeMillis() + ms
    var last = look(text, ms)
    while (true) {
        Thread.sleep(60)
        val now = look(text, until - System.currentTimeMillis())
        if (now == last) break
        last = now
    }
    device.click(last.centerX(), last.centerY())
}

private fun Driver.look(text: String, ms: Long): Rect {
    val until = System.currentTimeMillis() + ms
    var covered = 0L
    do {
        val (at, front) = onMain { Sight.of(text) to Sight.inFront() }
        if (at != null && front) return at
        // A search for a system dialog is the slow kind: only when one has kept the app from the touches for a while.
        if (front) covered = 0L
        else if (covered == 0L) covered = System.currentTimeMillis()
        else if (System.currentTimeMillis() - covered > 3_000) { dismissSystemDialog(); covered = 0L }
        Thread.sleep(100)
    } while (System.currentTimeMillis() < until)
    // Says what stands there instead, with a picture and the whole screen in words.
    find(text, 1)
    return onMain { Sight.of(text) } ?: throw AssertionError("\"$text\" came only after ${ms / 1000} s")
}

private fun <T> onMain(what: () -> T): T {
    var got: Result<T>? = null
    InstrumentationRegistry.getInstrumentation().runOnMainSync { got = runCatching(what) }
    return got!!.getOrThrow()
}
