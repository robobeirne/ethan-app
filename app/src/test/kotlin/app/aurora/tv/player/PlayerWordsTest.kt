package app.aurora.tv.ui.player

import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.AudioTrack
import app.aurora.silo.CastMember
import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.Item
import app.aurora.silo.Profile
import app.aurora.silo.Season
import app.aurora.silo.SettingKeys
import app.aurora.silo.SubtitleStyle
import app.aurora.silo.SubtitleTrack
import app.aurora.tv.AuroraApp
import app.aurora.tv.Graph
import app.aurora.tv.ui.components.MUSIC_OUT_MS
import app.aurora.tv.ui.components.fadeAway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Duration

/** The rules behind the player's words and choices, without a screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerWordsTest {
    private val demo = DemoCatalog(0)
    private val main = shadowOf(android.os.Looper.getMainLooper())

    private fun episode(id: String) = runBlocking { demo.item(id) }

    // ---- errors and waits

    @Test fun aRefusedStreamIsSaidWithoutACode() {
        val lines = listOf(401, 403, 404, 410, 416, 429, 500, 503, null).map(StreamFault::refused) + listOf(StreamFault.DROPPED, StreamFault.FILE, StreamFault.SOUND, StreamFault.DAMAGED, StreamFault.STOPPED)
        lines.forEach { assertFalse("no number or code in: $it", Regex("[0-9_]|HTTP|ERROR").containsMatchIn(it)) }
        assertTrue("busy and broken are not the same", StreamFault.refused(429) != StreamFault.refused(500))
    }

    @Test fun theWaitIsSaidAfterFiveSecondsAndAgainAfterFifteen() {
        assertNull(OpeningWait.line(4_999))
        assertEquals("Your server is preparing this", OpeningWait.line(5_000))
        assertEquals("Your server is preparing this", OpeningWait.line(14_999))
        assertEquals(OpeningWait.LONG, OpeningWait.line(15_000))
    }

    // ---- autoplay: one truth

    private fun graph(): Graph = ApplicationProvider.getApplicationContext<AuroraApp>().graph.also { it.enterDemo(true); it.store.profile = Profile("p1", "Alex", isPrimary = true); it.settings.nextCountdown = 10 }

    @Test fun offInThePlayerIsOffInSettingsAndKeepsTheSeconds() = runBlocking {
        val g = graph()
        assertEquals(10, AutoNext.seconds(g.settings, g.features))
        assertTrue(AutoNext.choose(g, 0))
        assertEquals("the switch Settings shows", JsonPrimitive(false), g.demoCatalog.profileSettings(listOf(SettingKeys.AUTO_NEXT))[SettingKeys.AUTO_NEXT])
        assertFalse(g.features.autoPlayNext)
        assertEquals("the wait is kept for the day it is on again", 10, g.settings.nextCountdown)
        assertEquals(0, AutoNext.seconds(g.settings, g.features))
        assertTrue(AutoNext.choose(g, 20))
        assertEquals(JsonPrimitive(true), g.demoCatalog.profileSettings(listOf(SettingKeys.AUTO_NEXT))[SettingKeys.AUTO_NEXT])
        assertEquals("a choice of seconds turns it on, whatever was off before", 20, AutoNext.seconds(g.settings, g.features))
    }

    @Test fun theWordsSayWhatWillHappen() {
        assertEquals("The next episode waits for you", AutoNext.words(0))
        assertEquals("The next episode starts by itself after 10 seconds", AutoNext.words(10))
    }

    @Test fun aSwitchOffForTheProfileCountsAsOff() {
        val g = graph()
        assertEquals(0, AutoNext.seconds(g.settings, g.features.copy(autoPlayNext = false)))
        g.settings.nextCountdown = 0
        assertEquals("the old Off among the seconds still counts", 0, AutoNext.seconds(g.settings, g.features))
    }

    // ---- what comes next

    @Test fun theNextEpisodeIsFoundInTheSeasonAndPastItsEnd() = runBlocking {
        val season = demo.episodes("s0", 1)
        assertEquals(season[1].id, (NextLook.after(demo, season[0]) as NextLook.Found).item.id)
        assertEquals("the first of the next season", demo.episodes("s0", 2).first().id, (NextLook.after(demo, season.last()) as NextLook.Found).item.id)
        assertEquals("a film has none", NextLook.None, NextLook.after(demo, episode("m0")))
        val over = demo.seasons("s0").filter { !it.isSpecials }.maxOf { it.number }
        assertEquals("the series is over", NextLook.None, NextLook.after(demo, demo.episodes("s0", over).last()))
    }

    @Test fun aFailedLookIsNotTheEndOfTheSeries() = runBlocking {
        val silent = object : Catalog by demo { override suspend fun episodes(seriesId: String, season: Int): List<Item> = throw IOException("no answer") }
        assertEquals(NextLook.Failed, NextLook.after(silent, episode("s0e1x1")))
        val half = object : Catalog by demo { override suspend fun seasons(seriesId: String): List<Season> = throw IOException("no answer") }
        assertEquals(NextLook.Failed, NextLook.after(half, demo.episodes("s0", 1).last()))
    }

    @Test fun theLookIsTriedAgainSoonAndThenOnceAMinute() {
        assertEquals(listOf(4_000L, 15_000L, 30_000L, 60_000L, 60_000L), (0..4).map(NextLook::waitBefore))
    }

    // ---- spoilers

    @Test fun everythingAfterThisEpisodeIsHeldBackInAnySeason() {
        fun ep(s: Int?, n: Int?, seen: Boolean = false, id: String = "x$s-$n") = Item(id = id, type = "episode", title = "T", seasonNumber = s, episodeNumber = n, userState = app.aurora.silo.UserState(played = seen))
        val now = ep(2, 4)
        assertFalse("the one playing", spoils(now, now))
        assertFalse("before it", spoils(ep(2, 3), now))
        assertTrue("after it", spoils(ep(2, 5), now))
        assertTrue("a later season", spoils(ep(3, 1), now))
        assertFalse("an earlier season, even a high number", spoils(ep(1, 9), now))
        assertFalse("seen before", spoils(ep(3, 1, seen = true), now))
        assertTrue("a special has no place in the order", spoils(ep(0, 1), now))
    }

    // ---- tracks

    private val tracks = listOf(
        SubtitleTrack("a", 0, codec = "subrip", language = "en", forced = true, label = "English Forced"),
        SubtitleTrack("b", 1, codec = "subrip", language = "en", hearingImpaired = true, label = "English SDH"),
        SubtitleTrack("c", 2, codec = "subrip", language = "en", label = "English"),
        SubtitleTrack("d", 3, codec = "subrip", language = "fr", label = "French"),
        SubtitleTrack("e", 4, codec = "hdmv_pgs_subtitle", language = "de", label = "German"),
    )

    @Test fun theLanguageUsedLastComesFirst() {
        assertEquals("the one with every line", "c", likelySubtitle(tracks, last = "eng", mine = "fr")?.trackId)
        assertEquals("else the profile's", "d", likelySubtitle(tracks, last = "it", mine = "fre")?.trackId)
        assertEquals("else the first with every line", "b", likelySubtitle(tracks, null, null)?.trackId)
        assertNull(likelySubtitle(emptyList(), "en", "en"))
    }

    @Test fun aSubtitleRowSaysWhatItDoesAndNoFormat() {
        assertEquals("Only the lines in another language", subtitlePlainly(tracks[0]))
        assertEquals("its name says so", "", subtitlePlainly(tracks[1]))
        assertEquals("", subtitlePlainly(tracks[2]))
        assertEquals("Pictures: their look can’t be changed", subtitlePlainly(tracks[4]))
        assertEquals("the line below says the rest", listOf("English", "English, sounds described", "English", "French", "German"), plainNames(tracks))
        assertEquals("two alike in every word are told apart", listOf("English 1", "English 2"), plainNames(listOf(tracks[2], tracks[2].copy(trackId = "c2"))))
    }

    @Test fun aSoundTrackSaysWhatTheBoxOnTheSetSays() {
        assertEquals("Dolby Digital+ · 5.1", audioPlainly(AudioTrack("eac3", "eng", null, 6, "5.1", true)))
        assertEquals("Stereo", audioPlainly(AudioTrack("aac", "eng", null, 2, "stereo")))
    }

    @Test fun theLanguageIsKeptForEachProfile() {
        val c = ApplicationProvider.getApplicationContext<AuroraApp>()
        SubtitleMemory.keep(c, "p1", "fr")
        assertEquals("fr", SubtitleMemory.last(c, "p1"))
        assertNull(SubtitleMemory.last(c, "p2"))
    }

    // ---- how subtitles look

    @Test fun aLookNotSavedGoesBack() {
        val shown = mutableListOf<SubtitleStyle>(); var told = 0; var up = false; var saved: SubtitleStyle? = null
        val k = StyleKeeper(CoroutineScope(Dispatchers.Main), save = { if (up) saved = it else throw IOException("no answer") }, show = { shown += it }, failed = { told++ })
        val old = SubtitleStyle(); k.held = old
        val big = old.copy(fontSize = "xlarge"); val large = old.copy(fontSize = "large")
        k.change(large); k.change(big)
        assertEquals("each step shows at once", listOf(large, big), shown)
        main.idleFor(Duration.ofMillis(StyleKeeper.WAIT_MS + 50))
        assertEquals("one failure, one line", 1, told)
        assertEquals("the old look is back", old, shown.last())
        up = true
        k.change(big); main.idleFor(Duration.ofMillis(StyleKeeper.WAIT_MS + 50))
        assertEquals(big, saved); assertEquals(big, k.held); assertEquals(1, told)
    }

    // ---- cast

    @Test fun anEpisodeWithoutPeopleBorrowsTheSeries() = runBlocking {
        val crew = listOf(CastMember("Isla Brandt", "Wren", personId = "p9"))
        val c = object : Catalog by demo { override suspend fun item(id: String): Item = if (id == "s0") demo.item(id).copy(cast = crew) else demo.item(id) }
        val e = episode("s0e1x1")
        assertEquals(crew, borrowedCast(c, e.copy(cast = emptyList())))
        assertEquals("its own come first", emptyList<CastMember>(), borrowedCast(c, e.copy(cast = crew)))
        assertEquals("a film borrows from no one", emptyList<CastMember>(), borrowedCast(c, episode("m0").copy(cast = emptyList())))
        val silent = object : Catalog by demo { override suspend fun item(id: String): Item = throw IOException("no answer") }
        assertEquals(emptyList<CastMember>(), borrowedCast(silent, e.copy(cast = emptyList())))
    }

    // ---- the bar

    @Test fun thePressesFollowTheChosenInterval() {
        assertEquals(15.0, scrubStep(0, right = true, back = 5.0, forward = 15.0), 0.0)
        assertEquals(-5.0, scrubStep(0, right = false, back = 5.0, forward = 15.0), 0.0)
        assertEquals("held, the steps grow", 30.0, scrubStep(9, true, 5.0, 15.0), 0.0)
        assertEquals(60.0, scrubStep(21, true, 5.0, 15.0), 0.0)
        assertEquals("and never shrink below the interval", 120.0, scrubStep(9, true, 60.0, 60.0), 0.0)
    }

    @Test fun theMusicLeavesInSixTenthsOfASecond() {
        val heard = mutableListOf<Float>(); var gone = false
        fadeAway(0.8f, { heard += it }) { gone = true }
        main.idleFor(Duration.ofMillis(MUSIC_OUT_MS / 2))
        assertFalse(gone); assertTrue("half way it is well down", heard.last() in 0.05f..0.4f)
        main.idleFor(Duration.ofMillis(MUSIC_OUT_MS / 2 + 10))
        assertTrue(gone); assertEquals(0f, heard.last(), 0f)
        assertEquals("never louder on the way", heard.sortedDescending(), heard)
    }
}
