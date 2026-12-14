package app.aurora.tv.ui.screens

import app.aurora.silo.Item
import app.aurora.silo.NotificationItem
import app.aurora.silo.Version
import app.aurora.tv.LiveAction
import app.aurora.tv.liveAction
import app.aurora.tv.ui.components.advisoryText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class InboxHistoryTest {
    private val today = LocalDate.of(2026, 12, 8)

    @Test fun watchedDatesReadLikeSpeech() {
        assertEquals("Today 21:05", watchedWhen("2026-12-08T21:05:00Z", today, ZoneOffset.UTC))
        assertEquals("Yesterday", watchedWhen("2026-12-07T09:00:00Z", today, ZoneOffset.UTC))
        assertEquals("Thu 3 Dec", watchedWhen("2026-12-03T09:00:00Z", today, ZoneOffset.UTC))
        assertEquals("2 Mar", watchedWhen("2026-03-02T09:00:00Z", today, ZoneOffset.UTC))
        assertEquals("2 Mar 2025", watchedWhen("2025-03-02T09:00:00Z", today, ZoneOffset.UTC))
        assertEquals("", watchedWhen("nonsense", today, ZoneOffset.UTC))
    }

    @Test fun notificationsInPlainWords() {
        val ep = NotificationItem("n1", "episode.available", seriesTitle = "Slow Horses", seasonNumber = 4, episodeNumber = 2, episodeTitle = "Hello Goodbye")
        assertEquals("New episode of Slow Horses" to "S4:E2  Hello Goodbye", notificationText(ep))
        assertEquals("Dune is ready to watch", notificationText(NotificationItem("n2", "request.fulfilled", seriesTitle = "Dune")).first)
        assertTrue(NotificationItem("n3", readAt = null).unread)
    }

    @Test fun versionsNameEditionPictureAndLength() {
        val v = Version("f1", "2160p", hdr = true, durationSeconds = 7260.0, editionRaw = "Extended Edition", fileSize = 38_000_000_000)
        assertEquals("Extended Edition · 4K HDR · 2h 1m", versionLabel(v))
        assertEquals("Extended Edition", versionLabel(v, short = true))
        assertEquals("1080p", versionLabel(Version("f2", "1080p"), short = true))
        // Two files of one size differ in sound, so the sound is named.
        val loud = Version("f3", "1080p", durationSeconds = 5400.0, audioTracks = listOf(app.aurora.silo.AudioTrack("ac3", title = "Commentary"), app.aurora.silo.AudioTrack("truehd", channels = 8, default = true)))
        assertEquals("1080p · TrueHD 7.1 · 1h 30m", versionLabel(loud))
        assertEquals("1080p · Dolby Digital+ 5.1", versionLabel(Version("f4", "1080p", audioTracks = listOf(app.aurora.silo.AudioTrack("eac3", channels = 6)))))
        // The title page's list has two lines a file, so the sound is never cut off.
        assertEquals("1080p", versionLabel(loud, sound = false, length = false))
        assertEquals("TrueHD 7.1 · 1h 30m", versionNote(loud))
        assertEquals(null, versionNote(Version("f5", "1080p")))
    }

    @Test fun ageAdviceAlwaysNamesItsSource() {
        assertEquals("Common Sense 10+", advisoryText(Item(id = "a", advisoryAge = 10, advisorySource = "commonsense")))
        assertEquals("Age 13+ (MDBList)", advisoryText(Item(id = "b", advisoryAge = 13, advisorySource = "mdblist")))
        assertNull(advisoryText(Item(id = "c")))
    }

    @Test fun liveFramesBecomeActions() {
        fun ev(event: String, data: String = "{}") = """{"type":"event","channel":"x","event":"$event","event_id":"1","timestamp":"t","data":$data}"""
        assertEquals(LiveAction.Home, liveAction(ev("user_state.changed", """{"change":"progress","playback_stopped":true}""")))
        assertNull(liveAction(ev("user_state.changed", """{"change":"progress"}"""))) // a progress tick mid-play
        assertEquals(LiveAction.Home, liveAction(ev("user_state.changed", """{"change":"watchlist","in_watchlist":true}""")))
        val n = liveAction(ev("notification.created", """{"id":"n9","type":"episode.available","series_title":"Show"}""")) as LiveAction.Notification
        assertEquals("n9", n.item?.id)
        assertEquals(LiveAction.Settings, liveAction(ev("user_settings.changed", """{"key":"catalog.show_advisory_age","scope":"profile"}""")))
        assertEquals(LiveAction.Reconnect, liveAction("""{"type":"access_changed"}"""))
        assertNull(liveAction("""{"type":"hello","channels":[]}"""))
        assertNull(liveAction("not json"))
    }
}
