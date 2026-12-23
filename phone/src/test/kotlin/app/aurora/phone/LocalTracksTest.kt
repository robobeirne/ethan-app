package app.aurora.phone

import androidx.media3.common.MimeTypes
import app.aurora.silo.AudioTrack
import app.aurora.touch.OfflineTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** With no server to ask, the phone picks a downloaded title's subtitles by the profile's settings. */
class LocalTracksTest {
    private val english = AudioTrack(language = "eng", default = true)
    private val french = AudioTrack(language = "fre")

    @Test fun automaticShowsSubtitlesForAnotherLanguageOnly() {
        assertNull("English sound, English reader", OfflineTracks.wanted(listOf(english), "en", "auto", "en").text)
        assertEquals("French sound, English reader", "en", OfflineTracks.wanted(listOf(french), "en", "auto", "en").text)
        assertNull("a file that does not say its language", OfflineTracks.wanted(listOf(AudioTrack()), "en", "auto", "en").text)
        assertNull("no language chosen", OfflineTracks.wanted(listOf(french), "en", "auto", null).text)
    }

    @Test fun theProfilesSoundDecidesBeforeTheFilesOwnDefault() {
        // The file starts in English, the profile hears French: subtitles in English help.
        assertEquals("en", OfflineTracks.wanted(listOf(english, french), "fr-FR", "auto", "en").text)
    }

    @Test fun offAndAlwaysMeanIt() {
        assertNull(OfflineTracks.wanted(listOf(french), "en", "off", "en").text)
        assertEquals("en", OfflineTracks.wanted(listOf(english), "en", "always", "en").text)
        assertEquals("always, with no language chosen, follows the sound", "en", OfflineTracks.wanted(listOf(english), null, "always", null).text)
    }

    @Test fun theFileBesideTheTitle() {
        fun s(l: String, forced: Boolean = false, sdh: Boolean = false) = app.aurora.silo.offline.OfflineSubtitle(language = l, forced = forced, hearingImpaired = sdh)
        val all = listOf(s("eng", forced = true), s("eng", sdh = true), s("en"), s("fre"))
        assertEquals("full before hard of hearing", 2, OfflineTracks.file(all, "en", "eng"))
        assertEquals("hard of hearing before none", 1, OfflineTracks.file(all.take(2), "en", "eng"))
        assertEquals("none wanted: the forced lines in the language heard", 0, OfflineTracks.file(all, null, "en-GB"))
        assertEquals("a language that is not there", -1, OfflineTracks.file(all, "de", "eng"))
        assertEquals(-1, OfflineTracks.file(all, null, null))
    }

    @Test fun subtitleFilesThePlayerReads() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, LocalTracks.mime("SRT"))
        assertEquals(MimeTypes.TEXT_VTT, LocalTracks.mime("webvtt"))
        assertEquals(MimeTypes.TEXT_SSA, LocalTracks.mime("ass"))
        assertNull("pictures of text need the film's own container", LocalTracks.mime("sup"))
    }
}
