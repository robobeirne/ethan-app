package app.aurora.tv

import app.aurora.silo.SubtitleTrack
import app.aurora.tv.ui.player.langName
import app.aurora.tv.ui.player.subtitleName
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleNameTest {
    private fun t(language: String?, label: String?, codec: String? = "subrip", forced: Boolean = false, cc: Boolean = false) =
        SubtitleTrack("t", 0, codec = codec, language = language, label = label, forced = forced, hearingImpaired = cc)

    @Test fun formatLabelGivesWayToLanguage() {
        assertEquals("English", subtitleName(t("en", "subrip")))
        assertEquals("English", subtitleName(t("eng", "SubRip")))
        assertEquals("French", subtitleName(t("fre", "SRT")))
        assertEquals("German", subtitleName(t("ger", "Movie.de.srt")))
        assertEquals("Spanish", subtitleName(t("es", "hdmv_pgs_subtitle", codec = "hdmv_pgs_subtitle")))
    }

    @Test fun usefulLabelsStay() {
        assertEquals("English · Commentary", subtitleName(t("en", "Commentary")))
        assertEquals("English SDH", subtitleName(t("en", "English SDH")))
        assertEquals("English · Forced", subtitleName(t("en", "English", forced = true)))
        assertEquals("English · CC", subtitleName(t("en", null, cc = true)))
    }

    @Test fun noLanguage() {
        assertEquals("Unknown language", subtitleName(t(null, "subrip")))
        assertEquals("Signs", subtitleName(t(null, "Signs")))
        assertEquals(null, langName("und"))
        assertEquals("Portuguese", langName("pt-BR"))
    }
}
