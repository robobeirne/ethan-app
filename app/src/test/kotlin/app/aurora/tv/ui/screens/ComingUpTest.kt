package app.aurora.tv.ui.screens

import app.aurora.silo.BoxSet
import app.aurora.silo.CalendarEvent
import app.aurora.silo.Item
import app.aurora.silo.SubtitleSyncJob
import app.aurora.tv.ui.player.syncOutcome
import app.aurora.tv.ui.player.timingText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ComingUpTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test fun daysReadLikeSpeech() {
        assertEquals("Today", dayHeading("2026-12-09", today))
        assertEquals("Tomorrow", dayHeading("2026-12-10", today))
        assertEquals("Friday 11 December", dayHeading("2026-12-11", today))
        assertEquals("Friday 1 January 2027", dayHeading("2027-01-01", today))
    }

    @Test fun eventLinesSayWhatArrives() {
        assertEquals("S2:E1", eventLine(CalendarEvent("e", "episode", "Show", seasonNumber = 2, episodeNumber = 1)))
        assertEquals("Digital release", eventLine(CalendarEvent("m", "movie", "Film", badges = listOf("digital"))))
        assertEquals("On disc", eventLine(CalendarEvent("m", "movie", "Film", badges = listOf("physical"))))
        assertEquals("Premiere", eventFlag(CalendarEvent("e", "episode", "Show", badges = listOf("season_premiere"))))
        assertEquals("Finale", eventFlag(CalendarEvent("e", "episode", "Show", badges = listOf("finale"))))
        assertNull(eventFlag(CalendarEvent("e", "episode", "Show")))
        assertEquals("s1", CalendarEvent("e", "episode", "Show", seriesId = "s1").target)
    }

    @Test fun boxSetProgressCountsFromSilo() {
        assertEquals("3 of 8 watched", boxSetProgress(BoxSet("b", movieCount = 8, playedCount = 3)))
        assertEquals("All 3 watched", boxSetProgress(BoxSet("b", movieCount = 3, playedCount = 3)))
        assertNull(boxSetProgress(BoxSet("b", movieCount = 3)))
    }

    @Test fun smallWordsForSmallControls() {
        assertEquals("Pick 3 to start", app.aurora.silo.discover.Taste.button(0))
        assertEquals("Pick 2 more", app.aurora.silo.discover.Taste.button(1))
        assertEquals("Done: 4 picked", app.aurora.silo.discover.Taste.button(4))
        assertEquals("Original timing", timingText(0))
        assertEquals("0.5 s later", timingText(500))
        assertEquals("1.2 s earlier", timingText(-1200))
        assertEquals("Matched to the audio.", syncOutcome(SubtitleSyncJob(status = "synced")))
        assertNull(syncOutcome(SubtitleSyncJob(status = "running")))
    }

    @Test fun dailyShowsGoByDate() {
        val e = Item(id = "e", type = "episode", seasonNumber = 2026, episodeNumber = 41, airDate = "2026-12-08", episodeLabels = "air_date")
        assertEquals("8 Dec 2026", e.episodeLabel)
        assertEquals("S1:E2", Item(id = "f", type = "episode", seasonNumber = 1, episodeNumber = 2, airDate = "2026-12-08").episodeLabel)
    }
}
