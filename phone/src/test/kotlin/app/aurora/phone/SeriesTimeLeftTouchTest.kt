package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import app.aurora.touch.SeriesRoom
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** How much of a series is left, on its page, and how long a card part-way through still runs. */
@OptIn(ExperimentalTestApi::class)
abstract class SeriesTimeLeftTouchBase(device: String) : SeriesTouchBase(device, "left") {
    private val line = "3 seasons, 21 episodes, 17 hours left. At your pace, done by 24 January."

    @Test fun aSeriesPageSaysWhatIsLeftAndWhenItWouldBeDone() {
        start(); openSeries()
        // A tablet has room for it over the episodes. A phone's first screen is for the next episode: there it closes the list.
        find(hasText(line)); see(hasText(line)); snap("series")
        assertTrue("${all()}", shows(hasText(line)))
    }

    @Test fun withoutAPaceTheDayIsLeftOut() {
        start()
        // A profile the pace book has not known for a week: the first sentence alone.
        SeriesRoom.desk(env).demoPace = false
        openSeries()
        find("episodes, 17 hours left."); see("episodes, 17 hours left."); snap("series-no-pace")
        assertTrue("${all()}", shows(hasText("3 seasons, 21 episodes, 17 hours left.")))
        assertFalse(shows("At your pace"))
        assertTrue("the book has noted the look: ${kept["prefs.p1.paceBook"]}", kept["prefs.p1.paceBook"].orEmpty().contains("s4=10@"))
    }

    @Test fun turnedOffNothingIsSaid() {
        kept["prefs.p1.seriesTimeLeft"] = "false"
        start(); openSeries()
        waitFor("Season 1 · 8.3"); toTheEnd()
        assertFalse("${all()}", shows("hours left"))
    }

    @Test fun cardsPartWayThroughSayHowLongTheyStillRun() {
        start()
        snap("home")
        val marks = all().filter { it.matches(Regex("(\\d+ h )?\\d+ min left")) }
        assertTrue("Continue watching on Home: ${all()}", marks.isNotEmpty())
    }

    @Test fun theFilmsTabsCardsSayItToo() {
        start(); tap("Films"); waitFor("Genres")
        find("Continue watching"); find(hasText(" left", substring = true))
        snap("films-tab")
        assertTrue("${all()}", all().any { it.matches(Regex("(\\d+ h )?\\d+ min left")) })
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneSeriesTimeLeftTouchTest : SeriesTimeLeftTouchBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletSeriesTimeLeftTouchTest : SeriesTimeLeftTouchBase("tablet")
