package app.aurora.tv

import app.aurora.silo.SettingKeys
import app.aurora.tv.ui.player.cappedKbps
import app.aurora.tv.ui.screens.SettingsPages
import app.aurora.tv.ui.screens.SettingsSection
import app.aurora.tv.ui.screens.kbpsText
import app.aurora.tv.ui.screens.seenWhen
import app.aurora.tv.ui.screens.webAddress
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class SettingsPagesTest {
    @Test fun everySiloPageIsThere() {
        val want = mapOf(
            SettingsSection.Playback to listOf("Playback", "Language and subtitles", "Your devices"),
            SettingsSection.Appearance to listOf("Cards and menus", "More scores", "Content warnings", "Title pages", "Accessibility", "Remote keys"),
            SettingsSection.Home to listOf("Home screen", "Libraries", "Taste and picks"),
            SettingsSection.Connections to listOf("Other apps", "Watch services", "Webhook sync", "History import"),
            SettingsSection.Account to listOf("Notifications", "Your data", "Profiles", "Account", "Signed-in sessions"),
        )
        want.forEach { (sec, titles) -> assertEquals(titles, SettingsPages.all.filter { it.section == sec }.map { it.title }) }
    }

    @Test fun webAddressNeverNeedsAScheme() {
        assertEquals("silo.example.com/settings/playback", webAddress("https://silo.example.com/", "playback"))
        assertEquals("10.0.0.2:8080/settings/sessions", webAddress("http://10.0.0.2:8080", "sessions"))
        assertEquals("Silo’s web app, Settings", webAddress(null, "x"))
    }

    @Test fun seenWhenReadsLikeSpeech() {
        val today = LocalDate.of(2026, 12, 9)
        assertEquals("today", seenWhen("2026-12-09T08:00:00Z", today, ZoneOffset.UTC))
        assertEquals("yesterday", seenWhen("2026-12-08T21:10:00Z", today, ZoneOffset.UTC))
        assertEquals("on 2 Dec", seenWhen("2026-12-02T07:45:00Z", today, ZoneOffset.UTC))
        assertEquals(null, seenWhen("not a date", today, ZoneOffset.UTC))
    }

    @Test fun bitrates() {
        assertEquals("8 Mbps", kbpsText(8_000))
        assertEquals("800 kbps", kbpsText(800))
        assertEquals(null, cappedKbps(null, null))
        assertEquals(20_000, cappedKbps(null, 20_000))
        assertEquals(20_000, cappedKbps(90_000, 20_000))
        assertEquals(9_000, cappedKbps(9_000, 20_000))
        assertEquals(90_000, cappedKbps(90_000, null))
    }

    @Test fun hiddenLibrariesInEveryShapeSiloStores() {
        assertEquals(emptySet<String>(), SettingKeys.libraryIds(null))
        assertEquals(emptySet<String>(), SettingKeys.libraryIds(JsonNull))
        assertEquals(setOf("3", "7"), SettingKeys.libraryIds(JsonArray(listOf(JsonPrimitive(3), JsonPrimitive(7)))))
        assertEquals(setOf("3"), SettingKeys.libraryIds(JsonPrimitive("[3]")))
        assertEquals(JsonArray(listOf(JsonPrimitive(3), JsonPrimitive(7))), SettingKeys.libraryIdsJson(listOf("7", "3")))
        assertEquals(JsonNull, SettingKeys.libraryIdsJson(emptyList()))
    }

    @Test fun featuresReadSilosPlaybackKeys() {
        val f = ServerFeatures.from(emptySet(), false, mapOf(
            SettingKeys.QUALITY to JsonPrimitive("1080p"), SettingKeys.MAX_BITRATE to JsonPrimitive(20000),
            SettingKeys.SKIP_BACK to JsonPrimitive(15), SettingKeys.SKIP_FORWARD to JsonPrimitive(45),
            SettingKeys.AUTO_NEXT to JsonPrimitive(false), SettingKeys.TITLE_ART to JsonPrimitive(false),
        ))
        assertEquals("1080p", f.preferredQuality)
        assertEquals(20000, f.maxBitrateKbps)
        assertEquals(15, f.skipBackSeconds)
        assertEquals(45, f.skipForwardSeconds)
        assertFalse(f.autoPlayNext)
        assertFalse(f.titleArt)
        val none = ServerFeatures.from(emptySet(), false, mapOf(SettingKeys.MAX_BITRATE to JsonNull))
        assertEquals("auto", none.preferredQuality)
        assertEquals(null, none.maxBitrateKbps)
        assertTrue(none.autoPlayNext && none.titleArt)
        assertEquals(10, none.skipBackSeconds)
    }
}
