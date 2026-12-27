package app.aurora.phone

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** The best answer stands right under the field after every word, whatever comes in above it later. */
abstract class SearchFromTheTopBase(device: String) : RoundTenUseBase(device) {
    /** How far down the list of answers stands: nought is its top. */
    private fun down(): Float = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes()
        .maxOf { it.config[SemanticsProperties.VerticalScrollAxisRange].value() }

    @Test fun everyWordStartsAtTheTop() {
        into(); tap("Search"); waitFor("Browse by genre")
        val field = { rule.onAllNodes(hasSetTextAction()).onFirst() }
        val seen = mutableListOf<Pair<String, Float>>()
        for (w in listOf("d", "co", "mer", "noor", "ni", "dra", "mer", "the")) {
            field().performTextReplacement(w)
            repeat(12) { rule.mainClock.advanceTimeBy(250); rule.waitForIdle() }
            seen += w to down()
            if (seen.size == 3) { shot("search-top"); assertTrue("box sets came in", shows(words("Box sets"))) }
        }
        assertEquals("$seen", emptyList<Pair<String, Float>>(), seen.filter { it.second > 0f })
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSearchFromTheTopTest : SearchFromTheTopBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSearchFromTheTopTest : SearchFromTheTopBase("tablet")
