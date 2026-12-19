package app.aurora.silo

import app.aurora.silo.lounge.AutoSkip
import app.aurora.silo.lounge.LiveStats
import app.aurora.silo.lounge.NextUp
import app.aurora.silo.lounge.OnDeck
import app.aurora.silo.lounge.PictureFit
import app.aurora.silo.lounge.PreviousKey
import app.aurora.silo.lounge.SpeedBook
import app.aurora.silo.lounge.SubtitleDelay
import app.aurora.silo.lounge.SubtitleLanguages
import app.aurora.silo.lounge.TrackNames
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class PlayerRulesTest {
    @Test fun pictureFitReadsSilosKeysAndFallsBackToFit() {
        assertEquals(PictureFit.Fill, PictureFit.of("fill"))
        assertEquals(PictureFit.Stretch, PictureFit.of("stretch"))
        assertEquals(PictureFit.Fit, PictureFit.of(null))
        assertEquals(PictureFit.Fit, PictureFit.of("zoom"))
        assertEquals(listOf("fit", "fill", "stretch"), PictureFit.entries.map { it.key })
    }

    @Test fun nextUpOpensAtTheCreditsMarkerFirst() {
        assertEquals(2500.0, NextUp.opensAt(2700.0, 2500.0, 30, keepCredits = false))
        // A marker past the end is no marker.
        assertEquals(2670.0, NextUp.opensAt(2700.0, 2800.0, 30, keepCredits = false))
    }

    @Test fun nextUpFollowsSilosPromptSeconds() {
        assertEquals(2640.0, NextUp.opensAt(2700.0, null, 60, keepCredits = false))
        assertEquals(2690.0, NextUp.opensAt(2700.0, null, 10, keepCredits = false))
        assertTrue(NextUp.open(2650.0, 2700.0, null, 60, keepCredits = false))
        assertFalse(NextUp.open(2650.0, 2700.0, null, 30, keepCredits = false))
    }

    @Test fun nextUpAtEndOpensForTheLastThreeSeconds() {
        assertEquals(2697.0, NextUp.opensAt(2700.0, null, 0, keepCredits = false))
        assertFalse(NextUp.open(2690.0, 2700.0, null, 0, keepCredits = false))
        assertTrue(NextUp.open(2698.0, 2700.0, null, 0, keepCredits = false))
        // A credits marker still opens it: the marker is the episode's own end.
        assertTrue(NextUp.open(2600.0, 2700.0, 2500.0, 0, keepCredits = false))
    }

    @Test fun keepCreditsWaitsForTheLastSeconds() {
        assertEquals(2688.0, NextUp.opensAt(2700.0, 2500.0, 60, keepCredits = true))
        assertNull(NextUp.opensAt(0.0, null, 30, keepCredits = true))
    }

    @Test fun aLongPromptNeverCoversHalfAShortClip() {
        assertEquals(60.0, NextUp.opensAt(120.0, null, 600, keepCredits = false))
    }

    @Test fun autoSkipNamesWhatWasSkipped() {
        assertEquals("Intro skipped", AutoSkip.done("intro"))
        assertEquals("Watch the recap", AutoSkip.undo("recap"))
        assertEquals("Skipped ahead", AutoSkip.done("advert"))
        assertEquals("Go back", AutoSkip.undo("advert"))
    }

    @Test fun previousRestartsFirstThenGoesBackAnEpisode() {
        assertEquals(PreviousKey.Does.Restart, PreviousKey.press(600.0, hasPrevious = true))
        assertEquals(PreviousKey.Does.Previous, PreviousKey.press(2.0, hasPrevious = true))
        assertEquals(PreviousKey.Does.Restart, PreviousKey.press(2.0, hasPrevious = false))
    }

    @Test fun previousEpisodeIsTheOneBeforeOrTheLastOfTheSeasonBefore() {
        fun ep(s: Int, n: Int) = Item(id = "s${s}e$n", type = "episode", title = "E$n", seasonNumber = s, episodeNumber = n)
        val two = (1..4).map { ep(2, it) }
        val one = (1..6).map { ep(1, it) }
        assertEquals("s2e2", PreviousKey.of(ep(2, 3), two, one)?.id)
        assertEquals("s1e6", PreviousKey.of(ep(2, 1), two, one)?.id)
        assertNull(PreviousKey.of(ep(1, 1), one))
        // A gap in the numbering: the nearest earlier one.
        assertEquals("s2e2", PreviousKey.of(ep(2, 4), two.filter { it.episodeNumber != 3 })?.id)
    }

    @Test fun subtitleDelayStepsInTenthsAndStopsAtTenSeconds() {
        assertEquals(300, SubtitleDelay.step(200, 100))
        assertEquals(-900, SubtitleDelay.step(100, -1000))
        assertEquals(10_000, SubtitleDelay.step(9_950, 100))
        assertEquals(-10_000, SubtitleDelay.step(-9_500, -1000))
        assertEquals(listOf("1 s earlier", "0.1 s earlier", "0.1 s later", "1 s later"), SubtitleDelay.steps.map { SubtitleDelay.stepLabel(it) })
    }

    @Test fun subtitleDelayAppliesOnceAndOnlyWhenChanged() {
        assertNull(SubtitleDelay.apply(500, 500))
        assertEquals("Use 0.3 s later", SubtitleDelay.apply(0, 300))
        assertEquals("Use 1.2 s earlier", SubtitleDelay.apply(0, -1200))
        assertEquals("Use the original timing", SubtitleDelay.apply(500, 0))
        assertEquals("Original timing", SubtitleDelay.text(0))
    }

    @Test fun audioRowsNameTheCodecAndMarkTheDefault() {
        val a = AudioTrack(codec = "eac3", language = "en", channels = 6, default = true)
        assertEquals("Dolby Digital+ · 5.1 · Default", TrackNames.audioDetail(a, several = true))
        assertEquals("Dolby Digital+ · 5.1", TrackNames.audioDetail(a, several = false))
        assertEquals("Dolby TrueHD · 7.1", TrackNames.audioDetail(AudioTrack(codec = "truehd", channels = 8), several = true))
        assertEquals("AAC · Stereo", TrackNames.audioDetail(AudioTrack(codec = "aac", layout = "stereo"), several = true))
        assertEquals("", TrackNames.audioDetail(AudioTrack(), several = true))
    }

    /** Fire TV Cube, 0.37.4: audio rows read "ATSC A/52A (AC-3)". A name that only repeats the format is dropped. */
    @Test fun anAudioNameThatOnlyRepeatsTheFormatIsDropped() {
        assertNull(TrackNames.plainTitle("ATSC A/52A (AC-3)"))
        assertNull(TrackNames.plainTitle("ATSC A/52B (AC-3, E-AC-3)"))
        assertNull(TrackNames.plainTitle("DTS-HD MA 5.1"))
        assertNull(TrackNames.plainTitle("  "))
        assertEquals("Director's commentary", TrackNames.plainTitle("Director's commentary"))
        assertEquals("English 5.1 Surround", TrackNames.plainTitle("English 5.1 Surround"))
    }

    @Test fun subtitleRowsNameTheFormatAndTheSource() {
        assertEquals("SRT · Default", TrackNames.subtitleDetail(SubtitleTrack("a", 1, "subrip", "en", default = true), several = true))
        assertEquals("PGS (picture)", TrackNames.subtitleDetail(SubtitleTrack("b", 2, "hdmv_pgs_subtitle", "en", delivery = "embedded"), several = true))
        assertEquals("ASS", TrackNames.subtitleDetail(SubtitleTrack("c", 3, "ass", "ja"), several = false))
    }

    @Test fun subtitleSearchOffersEveryLanguageOnce() {
        val first = SubtitleLanguages.first("ga-IE", "ja")
        assertEquals(listOf("ga", "en", "ja"), first)
        val rest = SubtitleLanguages.rest(first) { it }
        assertTrue(rest.none { it in first })
        assertEquals(SubtitleLanguages.more.size - 3, rest.size)
        assertEquals(rest.sorted(), rest)
        assertEquals(listOf("en"), SubtitleLanguages.first("en", "en"))
    }

    @Test fun onDeckTakesOneCardATitleAndLeavesOutTheSeriesJustFinished() {
        fun ep(series: String, n: Int) = Item(id = "$series-e$n", type = "episode", title = "E$n", seriesId = series, episodeNumber = n)
        val home = listOf(
            HomeSection("cw", "Continue Watching", "continue_watching", items = listOf(ep("a", 3), ep("done", 9), Item(id = "film1", title = "Film"))),
            HomeSection("nu", "Next Up", "next_up", items = listOf(ep("a", 4), ep("b", 1), ep("c", 2), ep("d", 5), ep("e", 1))),
            HomeSection("new", "Recently Added", "recently_added", items = listOf(Item(id = "x", title = "X"))),
        )
        val deck = OnDeck.pick(home, "done")
        assertEquals(listOf("a-e3", "film1", "b-e1", "c-e2"), deck.map { it.id })
        assertEquals(OnDeck.MAX, deck.size)
        assertTrue(OnDeck.pick(emptyList(), "done").isEmpty())
    }

    @Test fun speedsReachThreeTimes() {
        assertEquals(3f, SpeedBook.speeds.max())
        assertEquals("2.5×", SpeedBook.label(2.5f))
        assertEquals(2.5f, SpeedBook.get(SpeedBook.put("", "s1", 2.5f), "s1"))
    }

    @Test fun liveStatsReadInPlainUnits() {
        assertEquals("18.4 Mbps", LiveStats.mbps(18_400))
        assertEquals("640 kbps", LiveStats.mbps(640))
        assertNull(LiveStats.mbps(null))
        assertEquals("24 s ahead", LiveStats.buffer(23_600))
    }

    /** A wait says where it comes from: this device, the server, or the connection. */
    @Test fun aWaitNamesItsSource() {
        // Plenty held and still waiting: the device is behind, whatever the link does.
        assertEquals("This device is catching up.", LiveStats.waitReason(bufferedAheadMs = 14_000, msSinceLastByte = 9_000, flowingKbps = 2_000, needKbps = 20_000))
        // Nothing arriving: the server has gone quiet, as when it converts a file slower than it plays.
        assertEquals("Nothing has arrived from your server for 7 s.", LiveStats.waitReason(400, 7_300, 30_000, 20_000))
        // Bytes arriving slower than the stream uses them: the figures, and no blame on the wrong side.
        assertEquals("Only 9.2 Mbps arrives from your server. This stream needs 22.1 Mbps.", LiveStats.waitReason(400, 200, 9_200, 22_100))
        // A link faster than the stream, bytes flowing: no claim.
        assertNull(LiveStats.waitReason(400, 200, 40_000, 22_100))
        // Not one byte yet: the server has not started the stream.
        assertEquals(LiveStats.FIRST_BYTE, LiveStats.waitReason(0, null, null, 22_100))
        assertNull(LiveStats.waitReason(0, 200, 9_000, null))
        assertNull("a silence under the mark is no silence", LiveStats.waitReason(0, LiveStats.SILENT_MS - 1, null, null))
    }

    /** Subtitles the server must paint into a 4K film get a warning before the wait starts. */
    @Test fun paintedSubtitlesOnA4kFilmAreWarnedOf() {
        assertEquals(app.aurora.silo.lounge.BurnIn.NOTE, app.aurora.silo.lounge.BurnIn.note("burn_in_only", 3840, 2160))
        assertEquals(app.aurora.silo.lounge.BurnIn.NOTE, app.aurora.silo.lounge.BurnIn.note("burn_in_only", 3840, 1600))
        assertNull("a file the app draws costs the server nothing", app.aurora.silo.lounge.BurnIn.note("sidecar", 3840, 2160))
        assertNull(app.aurora.silo.lounge.BurnIn.note("embedded", 3840, 2160))
        assertNull("an HD film is made anew fast enough", app.aurora.silo.lounge.BurnIn.note("burn_in_only", 1920, 1080))
        assertNull("subtitles off", app.aurora.silo.lounge.BurnIn.note(null, 3840, 2160))
    }

    /** Once the player stops trying, the text says which side is slow, when the figures tell. */
    @Test fun aStoppedFilmSaysWhichSideIsSlow() {
        // The device report: 4.0 Mbps arriving, 38.2 needed, on a 702 Mbps Wi-Fi link. The room is not the slow side.
        val fast = LiveStats.stallCause(msSinceLastByte = 200, flowingKbps = 4_000, needKbps = 38_200, linkKbps = 702_000)
        assertEquals("Only 4.0 Mbps arrives from your server. This stream needs 38.2 Mbps. This device's own link runs at 702 Mbps, so the slow side is your server or the line to it.", fast)
        // A link near the stream's rate could be the cause: the figures only.
        assertEquals("Only 4.0 Mbps arrives from your server. This stream needs 38.2 Mbps.", LiveStats.stallCause(200, 4_000, 38_200, 54_000))
        assertEquals("Only 4.0 Mbps arrives from your server. This stream needs 38.2 Mbps.", LiveStats.stallCause(200, 4_000, 38_200, null))
        // Silence, and a stream which never sent a byte.
        assertEquals("Your server has sent nothing for 12 s.", LiveStats.stallCause(12_400, 30_000, 20_000, null))
        assertEquals("Your server has sent nothing yet.", LiveStats.stallCause(null, null, 20_000, null))
        // Data arriving fast enough and a still picture: the freeze of the report, which a fresh start mended.
        assertTrue(LiveStats.stallCause(200, 40_000, 22_100, 702_000).startsWith("Data arrives fast enough"))
        assertFalse("no blame without the stream's rate", LiveStats.stallCause(200, 4_000, null, 702_000).contains("slow side"))
    }

    @Test fun aStreamStillBeingMadeSeeksThroughTheServer() {
        val whole = app.aurora.silo.Timeline()
        assertFalse("a whole file seeks on its own", whole.needsRestartFor(5_000.0))
        val window = app.aurora.silo.Timeline(canSeekAnywhere = false, seekWindowStart = 300.0, seekWindowEnd = 2_000.0)
        assertTrue(window.needsRestartFor(2_500.0)); assertTrue(window.needsRestartFor(100.0)); assertFalse(window.needsRestartFor(400.0))
        // Silo's copy remux: a start, no end. A stream with no index reaches nothing on its own, so every jump is a new session.
        val open = app.aurora.silo.Timeline(canSeekAnywhere = false, seekWindowStart = 0.0, seekWindowEnd = null)
        assertTrue("a jump ahead in a stream with no index", open.needsRestartFor(1_624.0))
        assertTrue("ten seconds back in a stream with no index", open.needsRestartFor(50.0))
        // A growing playlist reaches what it holds, and no further.
        assertFalse(open.needsRestartFor(70.0, held = 0.0..95.0))
        assertTrue(open.needsRestartFor(1_624.0, held = 0.0..95.0))
    }
}
