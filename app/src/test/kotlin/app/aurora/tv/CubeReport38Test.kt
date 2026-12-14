package app.aurora.tv

import app.aurora.silo.FeatureState
import app.aurora.silo.HomeSection
import app.aurora.silo.Item
import app.aurora.tv.ui.player.Stuck
import app.aurora.tv.ui.screens.homeEpisode
import app.aurora.tv.ui.screens.requestsOffLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Faults a Fire TV Cube reported on 0.37.4, each held here by the rule that answers it. */
class CubeReport38Test {
    /**
     * Direct-play titles froze for minutes with an empty buffer and never came back. The 0.37.3
     * reopen waited for a full buffer, which a stalled stream never has. The stream is now opened
     * again at the same second after 15 s without movement, then 25 s, then 45 s, and no more.
     */
    @Test fun aStalledStreamIsOpenedAgainThreeTimesAtMost() {
        assertFalse("a short wait is left alone", Stuck.reopen(14_000, 0))
        assertTrue(Stuck.reopen(15_000, 0))
        assertFalse("the second try waits longer", Stuck.reopen(15_000, 1))
        assertTrue(Stuck.reopen(25_000, 1))
        assertFalse(Stuck.reopen(44_000, 2))
        assertTrue(Stuck.reopen(45_000, 2))
        assertFalse("after three tries the viewer decides", Stuck.reopen(600_000, 3))
        assertTrue("clean play for a minute earns the tries back", Stuck.CALM_MS >= 60_000L)
        assertTrue("a jump never lands on the last seconds, where the stream has nothing to send", Stuck.END_GUARD_S >= 5.0)
    }

    private fun episode(id: String, series: String, season: Int, number: Int) =
        Item(id, type = "episode", title = "E$number", seriesId = series, seasonNumber = season, episodeNumber = number)

    /**
     * Home's card named one episode and the series page another, for three series of ten.
     * The series page now follows the card Home shows for that series.
     */
    @Test fun theSeriesPageFollowsHomesCard() {
        val home = listOf(
            HomeSection("cw", "Continue Watching", sectionType = "continue_watching", items = listOf(episode("e9", "show-a", 3, 9), Item("m1", type = "movie", title = "Film"))),
            HomeSection("nu", "Next Up", sectionType = "next_up", items = listOf(episode("n7", "show-b", 1, 7))),
            HomeSection("new", "Recently Added", sectionType = "recently_added", items = listOf(episode("x1", "other", 1, 1))),
        )
        assertEquals("e9", homeEpisode("show-a", home)?.id)
        assertEquals("a Next Up card counts too", "n7", homeEpisode("show-b", home)?.id)
        assertNull("a row that resumes nothing says nothing", homeEpisode("other", home))
        assertNull(homeEpisode("show-a", null))
    }

    /** The no-results screen offered no request and gave no reason. It now says why. */
    @Test fun searchSaysWhyNoRequestIsOffered() {
        assertNull("requests work: the request rows speak for themselves", requestsOffLine(FeatureState(allowed = true, state = "available")))
        assertNull("no answer yet: say nothing", requestsOffLine(null))
        assertTrue(requestsOffLine(FeatureState(allowed = false, state = "available"))!!.startsWith("This profile may not request"))
        assertTrue(requestsOffLine(FeatureState(allowed = true, state = "available", requestsEnabled = false))!!.startsWith("Requests are switched off"))
        assertTrue(requestsOffLine(FeatureState(allowed = false, state = "not_configured"))!!.startsWith("Requests are switched off"))
        assertTrue(requestsOffLine(FeatureState())!!.contains("no request service"))
    }
}
