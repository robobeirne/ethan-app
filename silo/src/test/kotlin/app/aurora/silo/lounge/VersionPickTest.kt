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
}
