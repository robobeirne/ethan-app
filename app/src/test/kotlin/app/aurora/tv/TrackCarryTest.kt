package app.aurora.tv

import app.aurora.silo.AudioTrack
import app.aurora.silo.SubtitleTrack
import app.aurora.tv.ui.player.matchAudio
import app.aurora.tv.ui.player.matchSubtitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A track picked by hand carries to the next episode only when it has a real match there. */
class TrackCarryTest {
    private val next = listOf(
        AudioTrack(language = "eng", title = "English 5.1", channels = 6),
        AudioTrack(language = "fra", title = "Français", channels = 6),
        AudioTrack(language = "eng", title = "Commentary", channels = 2),
    )

    @Test fun audioFollowsLanguageAndName() {
        assertEquals(1, matchAudio(next, AudioTrack(language = "fr", title = "Français", channels = 6)))
        assertEquals(2, matchAudio(next, AudioTrack(language = "en", title = "Commentary", channels = 2)))
    }

    @Test fun audioFallsBackToChannelsThenLanguage() {
        assertEquals(2, matchAudio(next, AudioTrack(language = "en", title = "Director", channels = 2)))
        assertEquals(0, matchAudio(next, AudioTrack(language = "en", title = null, channels = 8)))
        assertNull(matchAudio(next, AudioTrack(language = "de", title = "Deutsch")))
    }

    private fun sub(id: String, lang: String?, forced: Boolean = false, hi: Boolean = false, label: String? = null) =
        SubtitleTrack(id, 0, "srt", lang, label, forced = forced, hearingImpaired = hi)

    @Test fun subtitlesKeepForcedAndSdh() {
        val list = listOf(sub("a", "eng", forced = true), sub("b", "eng"), sub("c", "eng", hi = true), sub("d", "spa"))
        assertEquals("c", matchSubtitle(list, sub("x", "en", hi = true))?.trackId)
        assertEquals("b", matchSubtitle(list, sub("x", "en"))?.trackId)
        assertEquals("a", matchSubtitle(list, sub("x", "en", forced = true))?.trackId)
        assertNull(matchSubtitle(list, sub("x", "fr")))
    }
}
