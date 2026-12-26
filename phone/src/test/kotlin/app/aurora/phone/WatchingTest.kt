package app.aurora.phone

import androidx.compose.ui.unit.dp
import app.aurora.silo.AudioTrack
import app.aurora.silo.Item
import app.aurora.silo.PlaybackPlan
import app.aurora.silo.SiloJson
import app.aurora.silo.StartedPlayback
import app.aurora.silo.Version
import app.aurora.touch.EpisodeEnd
import app.aurora.touch.Keep
import app.aurora.touch.PictureQuality
import app.aurora.touch.PictureTouches
import app.aurora.touch.SoundMemory
import app.aurora.touch.SoundWish
import app.aurora.touch.WayBack
import app.aurora.touch.belongs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules both hand-held players go by. */
class WatchingTest {
    private val one = Item("e1", "episode", "First Light", seriesId = "s1")
    private val film = Item("m1", "movie", "Harbour Lights")
    private fun t(l: String?, name: String? = null, ch: Int? = null, ad: Boolean = false) = SoundWish.Track(l, name, ad, ch)

    @Test fun aPickedSoundHoldsForTheSeriesAndNoFurther() {
        val w = SoundWish(one.belongs(), "fr", "French")
        assertTrue(w.holds(one.copy(id = "e2")))
        assertFalse(w.holds(one.copy(id = "x1", seriesId = "s2")))
        assertFalse(w.holds(film))
        assertTrue("a film keeps it through a fresh stream", SoundWish(film.belongs(), "fr", null).holds(film))
    }

    @Test fun theNearestTrackOfTheSameLanguageIsFound() {
        val w = SoundWish("s1", "fra", "VF 5.1", channels = 6)
        assertEquals("the same name first", 2, w.match(listOf(t("en"), t("fr", "VFQ", 6), t("fr", "VF 5.1", 2))))
        assertEquals("then as many channels", 1, w.match(listOf(t("fre", "VFQ", 2), t("fr", null, 6))))
        assertEquals("then the language", 1, w.match(listOf(t("en"), t("fr-CA", "VFQ", 2))))
        assertNull("the profile's own choice stands", w.match(listOf(t("en"), t("de"))))
    }

    @Test fun aTrackThatTellsThePictureStaysOne() {
        val all = listOf(t("en", "Stereo", 2), t("en", "Audio description", 2, ad = true))
        assertEquals(1, SoundWish("s1", "en", "Descriptive", described = true).match(all))
        assertEquals(0, SoundWish("s1", "en", "Surround", channels = 2).match(all))
        assertEquals("with no choice it is better than another language", 0, SoundWish("s1", "en", "Surround").match(listOf(all[1])))
    }

    @Test fun theServersListSaysWhichTrackToAskFor() {
        val file = listOf(AudioTrack("eac3", "eng", "Surround", 6), AudioTrack("aac", "fra", "VF", 2))
        assertEquals(1, SoundWish("s1", "fr", "VF").match(SoundWish.of(file)))
    }

    @Test fun theSoundOfASeriesIsRememberedForEachProfile() {
        val kept = HashMap<String, String?>()
        val keep = object : Keep { override fun get(key: String) = kept[key]; override fun set(key: String, value: String?) { kept[key] = value } }
        val mine = SoundMemory(keep, "p1")
        assertNull(mine.of(one))
        mine.put(SoundWish("s1", "fr", "VF\t5.1", channels = 6)); mine.put(SoundWish(film.belongs(), "de", null, described = true))
        val again = SoundMemory(keep, "p1").of(one.copy(id = "e9"))!!
        assertEquals(SoundWish("s1", "fr", "VF 5.1", channels = 6), again)
        assertTrue(mine.of(film)!!.described); assertNull(mine.of(film)!!.label)
        mine.put(SoundWish("s1", "en", null))
        assertEquals("the last pick counts", "en", mine.of(one)!!.language)
        assertNull("another profile has its own", SoundMemory(keep, "p2").of(one))
        repeat(100) { mine.put(SoundWish("x$it", "fr", null)) }
        assertNull("the oldest make room", mine.of(one))
    }

    @Test fun ratesAndHoursReadAsWords() {
        assertEquals("8 Mbps, 3.6 GB an hour", PictureQuality.cost(8_000))
        assertEquals("22 Mbps, 9.9 GB an hour", PictureQuality.cost(22_000))
        assertEquals("1.5 Mbps, 680 MB an hour", PictureQuality.cost(1_500))
        assertEquals("700 kbps, 320 MB an hour", PictureQuality.cost(700))
        assertNull(PictureQuality.cost(null)); assertNull(PictureQuality.cost(0))
    }

    private val BARE = """"delivery":"direct","stream":{"url":"/x","protocol":"file"}"""
    private fun started(plan: String, res: String?) = SiloJson.decodeFromString(PlaybackPlan.serializer(), plan).let { p ->
        val v = Version("9", resolution = res)
        StartedPlayback(film.copy(versions = listOf(v)), v, p, "S1", "I1", "https://media.example/x", 0.0)
    }

    @Test fun whatPlaysNowIsTheStreamNotTheFile() {
        val made = started("""{$BARE,"effective_recipe":{"height":720,"bitrate_kbps":4000},"available_qualities":[{"label":"auto"},{"label":"source","preserves_source":true,"bitrate_kbps":24000},{"label":"1080p","bitrate_kbps":8000},{"label":"720p","bitrate_kbps":4000}]}""", "2160p")
        assertEquals("720p", PictureQuality.now(made))
        assertEquals("the file as it is", "4K", PictureQuality.now(started("{$BARE}", "2160p")))
        val l = PictureQuality.choices(made, "720p", false)
        assertEquals(listOf("Auto", "Original", "1080p", "720p"), l.map { it.name })
        assertEquals(listOf("720p"), l.filter { it.chosen }.map { it.label })
        assertEquals("24 Mbps, 10.8 GB an hour", l[1].under)
        assertTrue("a lowered stream says how to undo it", PictureQuality.choices(made, "auto", true).first().under!!.contains("restore"))
        assertTrue("one size only: no list", PictureQuality.choices(started("{$BARE}", "1080p"), "auto", false).isEmpty())
    }

    @Test fun whoeverAskedForTheCreditsIsAskedAgain() {
        assertTrue(EpisodeEnd.playsOn(askedForCredits = false, countdown = 10))
        assertFalse(EpisodeEnd.playsOn(askedForCredits = true, countdown = 10))
        assertFalse("no countdown, no start by itself", EpisodeEnd.playsOn(askedForCredits = false, countdown = null))
    }

    @Test fun theWayBackLeadsToTheFirstPlaceLeft() {
        assertEquals(1_234_000L, WayBack.after(null, 1_234_000, 2_000_000))
        assertEquals("a second slip keeps the first place", 1_234_000L, WayBack.after(1_234_000, 2_000_000, 2_500_000))
        assertNull("a nudge needs none", WayBack.after(null, 1_234_000, 1_237_000))
        assertNull("back where it was: nothing to go back to", WayBack.after(1_234_000, 2_000_000, 1_235_000))
    }

    private fun keep(vararg first: Pair<String, String>) = object : Keep { val kept = HashMap<String, String?>(first.toMap()); override fun get(key: String) = kept[key]; override fun set(key: String, value: String?) { kept[key] = value } }

    @Test fun eachTouchIsShownOnceOneToAFilm() {
        val k = keep()
        assertEquals(PictureTouches.all.map { it.how }, List(PictureTouches.all.size) { PictureTouches.hint(k)!!.how })
        assertNull(PictureTouches.hint(k))
    }

    private fun episode(n: Int, at: Double, of: Double = 2_000.0) = app.aurora.silo.Item("e$n", "episode", "Part $n", seasonNumber = 1, episodeNumber = n, positionSeconds = at, durationSeconds = of)

    @Test fun theNextEpisodeGoesOnWhereItWasLeft() {
        assertEquals("half seen: it resumes", 900.0, app.aurora.touch.NextEpisode.start(episode(2, 900.0)), 0.0)
        assertEquals("never seen: from the start", 0.0, app.aurora.touch.NextEpisode.start(episode(2, 0.0)), 0.0)
        assertEquals("left in its credits: from the start", 0.0, app.aurora.touch.NextEpisode.start(episode(2, 1_960.0)), 0.0)
        assertEquals("Back to S1:E1, 20:34", app.aurora.touch.NextEpisode.back(episode(1, 0.0), "20:34"))
    }

    @Test fun aShortAbsencePlaysOnALongOneWaits() {
        assertTrue(app.aurora.touch.ComingBack.playsOn(played = true, awayMs = 20_000))
        assertFalse("it was paused before", app.aurora.touch.ComingBack.playsOn(played = false, awayMs = 20_000))
        assertFalse(app.aurora.touch.ComingBack.playsOn(played = true, awayMs = 61_000))
    }

    @Test fun anUprightScreenPutsThePictureOnTop() {
        val (top, tall) = uprightPicture(411.dp, 891.dp, 24.dp)!!
        assertEquals(80.dp, top); assertEquals(411.dp * 9f / 16f, tall)
        assertNotNull(uprightPicture(360.dp, 640.dp, 24.dp))
        assertNull("on its side", uprightPicture(891.dp, 411.dp, 0.dp))
        assertNull("half a split screen has no room under the picture", uprightPicture(411.dp, 430.dp, 0.dp))
    }

    @Test fun faultsNameTheDeviceAndTheTitle() {
        val sound = androidx.media3.common.PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
        assertTrue(PlayerWords.stopped(sound, "tablet").startsWith("This tablet"))
        assertTrue(PlayerWords.stopped(androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, "phone", episode = true).contains("episode"))
    }
}
