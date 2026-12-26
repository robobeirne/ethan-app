package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage

/** Runs [wait]. Where it finds nothing, a picture of what stood there instead is left beside the others, and the fault goes on. */
internal fun ComposeTestRule.orPicture(test: Any, wait: () -> Unit) = try { wait() } catch (e: Throwable) {
    runCatching { onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/FAILED-${test::class.simpleName}.png") }
    throw e
}

/** What stands on the screen now, for a test that measures it. It is drawn on every run, also where no other picture is kept. */
internal fun SemanticsNodeInteraction.pixels(file: String): android.graphics.Bitmap {
    captureRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
    return android.graphics.BitmapFactory.decodeFile(file)
}

/** Lets the demo's pictures, which another thread draws, arrive and fade in, however busy the machine is. */
internal fun ComposeTestRule.hung() {
    waitForIdle()
    var n = 0
    while (app.aurora.touch.design.DemoScenes.drawing > 0 && n++ < 60) { Thread.sleep(50); mainClock.advanceTimeByFrame(); waitForIdle() }
    repeat(2) { mainClock.advanceTimeBy(400); waitForIdle() }
}

/**
 * Goes to a place on the bar or the rail as a person does: a place comes back as it was left, and one more
 * tap closes what stood open on it. [first] are words of its first page.
 */
internal fun ComposeTestRule.place(name: String, first: String) {
    val door = (hasText(name) or hasContentDescription(name) or hasContentDescription("$name, ", substring = true)) and hasClickAction()
    val there = hasText(first, substring = true) or hasContentDescription(first, substring = true)
    repeat(3) {
        if (it > 0 && onAllNodes(there).fetchSemanticsNodes().isNotEmpty()) return
        onAllNodes(door).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        repeat(12) { waitForIdle(); if (onAllNodes(there).fetchSemanticsNodes().isNotEmpty()) return; Thread.sleep(50); mainClock.advanceTimeBy(200) }
    }
    orPicture(this) { check(onAllNodes(there).fetchSemanticsNodes().isNotEmpty()) { "no \"$first\" at $name" } }
}

/** A part of Films or Series. On a phone those that do not fit stand behind More, or behind the name of the open one of them. */
internal fun ComposeTestRule.part(name: String) {
    val door = (hasText(name) or hasContentDescription(name)) and hasClickAction()
    fun there() = onAllNodes(door).fetchSemanticsNodes().isNotEmpty()
    if (!there()) for (more in listOf("More", "Best of", "For you", "Continue")) {
        val m = hasContentDescription(more) and hasClickAction()
        if (onAllNodes(m).fetchSemanticsNodes().isEmpty()) continue
        onAllNodes(m).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        repeat(20) { if (!there()) { waitForIdle(); mainClock.advanceTimeBy(100) } }
        if (there()) break
    }
    onAllNodes(door).onLast().performSemanticsAction(SemanticsActions.OnClick); waitForIdle()
}
