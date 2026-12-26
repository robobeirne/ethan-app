package app.aurora.phone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.aurora.touch.MoreDots
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The dots of a card's menu, half under the bar. iPhone's own check counts every node it meets there, and one without words is a fault. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class CutDotsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun halfOutOfSightTheyLeaveNothingWithoutWords() {
        var taps = 0
        val down = mutableStateOf(80.dp)
        rule.setContent { Box(Modifier.size(100.dp).clipToBounds().testTag("room")) { MoreDots("Options for Meridian", Modifier.offset(y = down.value), bare = true) { taps++ } } }
        fun nodes() = rule.onNodeWithTag("room", useUnmergedTree = true).fetchSemanticsNode().children
        rule.waitForIdle()
        assertEquals("nothing is left to stop on", emptyList<String>(), nodes().map { it.config.toString() })
        rule.onNodeWithTag("room").performTouchInput { click(Offset(24.dp.toPx(), 90.dp.toPx())) }
        rule.waitForIdle(); assertEquals("a finger still opens the menu", 1, taps)
        rule.runOnUiThread { down.value = 40.dp }; rule.waitForIdle()
        assertEquals("whole again it has its words", 1, nodes().size)
        rule.onNode(hasContentDescription("Options for Meridian") and hasClickAction()).performTouchInput { click() }
        rule.waitForIdle(); assertEquals(2, taps)
    }
}
