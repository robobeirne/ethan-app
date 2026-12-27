package app.aurora.silo.lounge

import app.aurora.silo.AudioTrack
import app.aurora.silo.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which file plays when the viewer picked none: the server's own rule, and sound this device plays first. */
class VersionPickTest {
    private val cube: (String) -> Boolean = { it in setOf("aac", "mp3", "ac3", "eac3", "flac", "opus", "pcm") }
    private fun file(id: String, res: String, vararg sound: String, hdr: Boolean = false, edition: String? = null, part: Int = 0) =
        Version(id, res, hdr = hdr, audioTracks = sound.map { AudioTrack(codec = it.substringBefore(":"), title = it.substringAfter(":", "")) }, editionKey = edition, editionRaw = edition, part = part)

    @Test fun theBestPictureWinsOverTheFileLastWatched() {
        val list = listOf(file("uhd", "2160p", "eac3", hdr = true), file("hd", "1080p", "truehd", "ac3"))
        assertEquals("uhd", VersionPick.auto(list, lastFileId = "hd", plays = cube)?.fileId)
    }

    @Test fun ofTwoFilesTheSameSizeTheOneWhoseSoundPlaysGoesFirst() {
        val list = listOf(file("lossless", "1080p", "dts-hd ma", "dts:Commentary by the director"), file("dolby", "1080p", "dts-hd ma", "ac3"))
        assertEquals("dolby", VersionPick.auto(list, plays = cube)?.fileId)
        // A receiver which takes DTS plays the first as it is.
        assertEquals("lossless", VersionPick.auto(list) { cube(it) || it == "dts" }?.fileId)
    }

    @Test fun aSmallerPictureIsNeverTakenForItsSound() {
        val list = listOf(file("uhd", "2160p", "truehd"), file("hd", "1080p", "ac3"))
        assertEquals("uhd", VersionPick.auto(list, plays = cube)?.fileId)
    }

    @Test fun aCommentaryInDolbyDoesNotCountAsTheFilmsSound() {
        val v = file("a", "1080p", "truehd", "ac3:Commentary with the cast")
        assertFalse(VersionPick.soundPlays(v, cube))
        assertTrue(VersionPick.soundPlays(file("b", "1080p", "truehd", "ac3"), cube))
        assertTrue("a file which lists no sound is not held back", VersionPick.soundPlays(Version("c", "1080p"), cube))
    }

    /**
     * "Default version", a setting kept per Fire TV: a bedroom set on weak Wi-Fi and a living room set on cable
     * share one profile and need different files. Best is the rule above and stays the default.
     */
    @Test fun theFireTvsOwnDefaultNarrowsTheChoiceOfFile() {
        // As on the server which prompted this: the 4K file is the lighter one, the 1080p file carries lossless sound.
        val uhd = file("uhd", "2160p", "eac3", hdr = true).copy(bitrate = 24_897)
        val hd = file("hd", "1080p", "truehd", "ac3").copy(bitrate = 38_153)
        val small = file("small", "720p", "aac").copy(bitrate = 4_000)
        val list = listOf(uhd, hd, small)
        assertEquals("uhd", VersionPick.auto(list, plays = cube)?.fileId)
        assertEquals("uhd", VersionPick.auto(list, prefer = VersionPick.BEST, plays = cube)?.fileId)
        assertEquals("hd", VersionPick.auto(list, prefer = VersionPick.HD, plays = cube)?.fileId)
        assertEquals("small", VersionPick.auto(list, prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // 1080p is not always the smaller file. Smallest goes by the data, not by the picture.
        assertEquals("uhd", VersionPick.auto(listOf(uhd, hd), prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // A title with 4K files only still plays in 4K: the setting chooses a file and never asks for a conversion.
        assertEquals("uhd", VersionPick.auto(listOf(uhd), prefer = VersionPick.HD, plays = cube)?.fileId)
        // No 1080p file: the best one below it.
        assertEquals("small", VersionPick.auto(listOf(uhd, small), prefer = VersionPick.HD, plays = cube)?.fileId)
        // The profile's own limit still holds beside it.
        assertEquals("small", VersionPick.auto(list, quality = "720p", prefer = VersionPick.HD, plays = cube)?.fileId)
        assertEquals("hd", VersionPick.auto(listOf(uhd, hd), quality = "1080p", prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // The cut last watched is kept: the setting chooses among its files only.
        val long = file("long", "1080p", "ac3", edition = "Extended").copy(bitrate = 2_000)
        assertEquals("small", VersionPick.auto(list + long, prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        assertEquals("long", VersionPick.auto(list + long, lastEdition = "Extended", prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // A word the setting does not know is Best.
        assertEquals("uhd", VersionPick.auto(list, prefer = "something else", plays = cube)?.fileId)
    }

    @Test fun theSmallestFileIsFoundFromWhateverTheServerGives() {
        // Bits a second on one page, kilobits on another: the same file either way.
        assertEquals(24_897L, VersionPick.kbps(24_897_000)); assertEquals(24_897L, VersionPick.kbps(24_897))
        val a = file("a", "1080p", "ac3").copy(bitrate = 9_000_000)
        val b = file("b", "1080p", "ac3").copy(bitrate = 4_000)
        assertEquals("b", VersionPick.auto(listOf(a, b), prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // No rate: the size over the length.
        val c = file("c", "2160p", "eac3").copy(fileSize = 14_000_000_000, durationSeconds = 5_580.0)
        val d = file("d", "1080p", "ac3").copy(fileSize = 26_000_000_000, durationSeconds = 5_580.0)
        assertEquals("c", VersionPick.auto(listOf(d, c), prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // Two files of one size: the one whose sound plays, as in the usual rule.
        val e = file("e", "1080p", "truehd").copy(bitrate = 10_000)
        val f = file("f", "1080p", "ac3").copy(bitrate = 10_200)
        assertEquals("f", VersionPick.auto(listOf(e, f), prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        // A file with neither figure: no fair comparison, so the usual rule decides.
        val g = file("g", "2160p", "eac3")
        assertEquals("g", VersionPick.auto(listOf(b, g), prefer = VersionPick.SMALLEST, plays = cube)?.fileId)
        assertEquals("Best this television plays", VersionPick.label("nonsense"))
        assertEquals(listOf("best", "1080p", "smallest"), VersionPick.choices.map { it.first })
    }

    @Test fun theViewersLimitAndTheDevicesLimitBothHold() {
        val list = listOf(file("uhd", "2160p", "eac3"), file("hd", "1080p", "ac3"), file("small", "720p", "aac"))
        assertEquals("hd", VersionPick.auto(list, quality = "1080p", plays = cube)?.fileId)
        assertEquals("hd", VersionPick.auto(list, quality = "auto", deviceMax = "1080p", plays = cube)?.fileId)
        assertEquals("small", VersionPick.auto(list, quality = "720p", deviceMax = "2160p", plays = cube)?.fileId)
        assertEquals("uhd", VersionPick.auto(list, quality = "auto", deviceMax = "2160p", plays = cube)?.fileId)
        // Nothing under the limit: the smallest file there is.
        assertEquals("hd", VersionPick.auto(list.take(2), quality = "480p", plays = cube)?.fileId)
    }

    @Test fun cutsStayApart() {
        val list = listOf(
            file("long-uhd", "2160p", "eac3", edition = "extended"), file("std-hd", "1080p", "ac3"),
            file("long-hd", "1080p", "ac3", edition = "extended"),
        )
        // Nothing remembered: the standard cut, though the longer one has the better picture.
        assertEquals("std-hd", VersionPick.auto(list, plays = cube)?.fileId)
        // The longer cut was watched last, on its smaller file: the longer cut again, on its best file.
        assertEquals("long-uhd", VersionPick.auto(list, lastFileId = "long-hd", plays = cube)?.fileId)
        // The server's memory of the cut counts before the file.
        assertEquals("std-hd", VersionPick.auto(list, lastFileId = "long-hd", lastEdition = "", plays = cube)?.fileId)
        assertEquals("long-uhd", VersionPick.auto(list, lastEdition = "Extended", plays = cube)?.fileId)
    }

    @Test fun theatricalComesBeforeOtherNamedCuts() {
        val list = listOf(file("a", "2160p", "eac3", edition = "directors"), file("b", "1080p", "ac3", edition = "theatrical"))
        assertEquals("b", VersionPick.auto(list, plays = cube)?.fileId)
    }

    @Test fun aFilmInSeveralFilesStartsAtItsFirst() {
        val list = listOf(file("one", "1080p", "ac3", part = 1), file("two", "1080p", "ac3", part = 2))
        assertEquals("one", VersionPick.auto(list.reversed(), plays = cube)?.fileId)
        assertEquals("one", VersionPick.auto(list, lastFileId = "two", plays = cube)?.fileId)
        assertEquals("two", VersionPick.auto(list, lastFileId = "two", resuming = true, plays = cube)?.fileId)
    }

    @Test fun sizesAndSoundNamesAreRead() {
        assertEquals(2160, VersionPick.height("4K"))
        assertEquals(2160, VersionPick.height("2160p"))
        assertEquals(1080, VersionPick.height("1080"))
        assertEquals(480, VersionPick.height("SD"))
        assertNull(VersionPick.height("auto"))
        assertNull(VersionPick.height(null))
        assertEquals("dts", VersionPick.codec("DTS-HD MA"))
        assertEquals("truehd", VersionPick.codec("TrueHD"))
        assertEquals("eac3", VersionPick.codec("E-AC-3"))
        assertNull(VersionPick.auto(emptyList()))
    }

    /** 0.54: what the line brings counts, where the viewer wants a file it carries. */
    @Test fun onAThinLineTheBestFileItCarriesPlays() {
        val remux = file("remux", "2160p", "eac3").copy(bitrate = 72_000)
        val hd = file("hd", "1080p", "ac3").copy(bitrate = 12_000)
        val small = file("small", "720p", "aac").copy(bitrate = 4_000)
        val list = listOf(remux, hd, small)
        fun on(line: Int?, of: List<Version> = list) = VersionPick.auto(of, lineKbps = line, plays = cube)?.fileId
        assertEquals("nobody knows the line", "remux", on(null))
        assertEquals("remux", on(90_000))
        assertEquals("a fifth more is needed than the average", "hd", on(80_000))
        assertEquals("small", on(13_000))
        assertEquals("none is carried: the lightest stops least", "small", on(2_000))
        // Two files at 4K: the lighter one keeps the picture's size.
        assertEquals("web", on(40_000, list + file("web", "2160p", "eac3").copy(bitrate = 18_000)))
        // A file which is hardly lighter helps nobody, and one without a figure is not judged.
        assertEquals("remux", on(40_000, listOf(remux, hd.copy(bitrate = 65_000))))
        assertEquals("remux", on(40_000, listOf(remux.copy(bitrate = null), hd)))
        // The other cut of a film is another film.
        assertEquals("remux", on(40_000, listOf(remux, file("long", "1080p", "ac3", edition = "extended").copy(bitrate = 9_000))))
    }
}
