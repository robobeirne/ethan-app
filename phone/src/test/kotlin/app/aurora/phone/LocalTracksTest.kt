package app.aurora.phone

import androidx.media3.common.MimeTypes
import app.aurora.silo.AudioTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** With no server to ask, the phone picks a downloaded title's subtitles by the profile's settings. */
class LocalTracksTest {
    private val english = AudioTrack(language = "eng", default = true)
    private val french = AudioTrack(language = "fre")

    @Test fun automaticShowsSubtitlesForAnotherLanguageOnly() {
        assertNull("English sound, English reader", LocalTracks.wanted(listOf(english), "en", "auto", "en").text)
        assertEquals("French sound, English reader", "en", LocalTracks.wanted(listOf(french), "en", "auto", "en").text)
        assertNull("a file that does not say its language", LocalTracks.wanted(listOf(AudioTrack()), "en", "auto", "en").text)
        assertNull("no language chosen", LocalTracks.wanted(listOf(french), "en", "auto", null).text)
    }

    @Test fun theProfilesSoundDecidesBeforeTheFilesOwnDefault() {
        // The file starts in English, the profile hears French: subtitles in English help.
        assertEquals("en", LocalTracks.wanted(listOf(english, french), "fr-FR", "auto", "en").text)
    }

    @Test fun offAndAlwaysMeanIt() {
        assertNull(LocalTracks.wanted(listOf(french), "en", "off", "en").text)
        assertEquals("en", LocalTracks.wanted(listOf(english), "en", "always", "en").text)
        assertEquals("always, with no language chosen, follows the sound", "en", LocalTracks.wanted(listOf(english), null, "always", null).text)
    }

    @Test fun subtitleFilesThePlayerReads() {
        assertEquals(MimeTypes.APPLICATION_SUBRIP, LocalTracks.mime("SRT"))
        assertEquals(MimeTypes.TEXT_VTT, LocalTracks.mime("webvtt"))
        assertEquals(MimeTypes.TEXT_SSA, LocalTracks.mime("ass"))
        assertNull("pictures of text need the film's own container", LocalTracks.mime("sup"))
    }
}
