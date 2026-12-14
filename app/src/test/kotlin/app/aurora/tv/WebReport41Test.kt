package app.aurora.tv

import androidx.test.core.app.ApplicationProvider
import app.aurora.silo.ActiveStream
import app.aurora.silo.StartRefusal
import app.aurora.silo.lounge.SoundPick
import app.aurora.tv.device.DeviceCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * From the server's own pages, read on 14 December 2026 beside the 0.40.0 retest.
 *
 * Both "4K" films of that retest had played in their 1080p versions, whose main sound is TrueHD or DTS-HD.
 * A Fire TV decodes neither, and one of the two files also carries plain Dolby Digital 5.1. Silo picks that
 * track by itself, but sends the file untouched only to a client which says it selects the track. The app
 * never said so, and the film was remade on the server: a stream slot on every jump, on an account allowed two.
 */
@RunWith(RobolectricTestRunner::class)
class WebReport41Test {
    @Test fun theAppSaysItSelectsTheSoundTrackOfAFileItself() {
        val context = DeviceCapabilities.measure(ApplicationProvider.getApplicationContext(), "0.42.0").context
        assertTrue("the file itself", SoundPick.CLAIM in context.deliveries.getValue(SoundPick.ORIGINAL).validatedClaims)
        // A stream the server makes carries one sound track: nothing to select there.
        assertFalse(SoundPick.CLAIM in context.deliveries.getValue("progressive").validatedClaims)
        assertFalse(SoundPick.CLAIM in context.deliveries.getValue("hls").validatedClaims)
    }

    @Test fun theTrackThePlanNamesIsSelectedOnlyWhenTheStreamIsTheFile() {
        // TrueHD first, Dolby Digital 5.1 second, two commentaries: the plan names the second.
        assertEquals(1, SoundPick.at(planIndex = 1, delivery = "original_http", fileTracks = 4))
        // The default track needs no selecting, but selecting it does no harm.
        assertEquals(0, SoundPick.at(0, "original_http", 4))
        // A remade stream carries the one track already.
        assertNull(SoundPick.at(1, "server_remux_progressive", 4))
        assertNull(SoundPick.at(1, "server_transcode_hls", 4))
        // One sound track, no plan, or a number the file does not have: leave the player alone.
        assertNull(SoundPick.at(0, "original_http", 1))
        assertNull(SoundPick.at(null, "original_http", 4))
        assertNull(SoundPick.at(4, "original_http", 4))
        assertNull(SoundPick.at(-1, "original_http", 4))
    }

    @Test fun aNumberCountedInTheFileOnlyFitsAStreamWhichListsEveryTrack() {
        assertTrue(SoundPick.fits(listed = 4, fileTracks = 4))
        // The player found fewer tracks than the file has: the plan's number would land on another track.
        assertFalse(SoundPick.fits(3, 4))
        assertFalse(SoundPick.fits(0, 0))
    }

    /**
     * The account plays two videos at once and the household has two televisions and a phone on it.
     * Silo's refusal says only that the limit is reached. The app adds what is playing and where.
     */
    @Test fun aRefusalAtTheLimitSaysWhatIsPlaying() {
        val playing = listOf(
            ActiveStream(title = "Weather Report", series = "Lowtide", season = 1, episode = 4, paused = true, client = "Aurora 0.42", profile = "Alex"),
            ActiveStream(title = "The Lantern Keeper", client = "Silo for iPhone 1.4"),
        )
        val text = StartRefusal.atLimit("Your account is already playing as many videos at once as it's allowed to.", playing)
        assertTrue(text, text.startsWith("Your account is already playing as many videos at once as it's allowed to."))
        assertTrue(text, "Lowtide S1:E4, paused, on Aurora 0.42 (Alex)" in text)
        assertTrue(text, "The Lantern Keeper, on Silo for iPhone 1.4" in text)
        assertTrue(text, text.endsWith("Stop one of them, then try again."))
    }

    @Test fun aRefusalWithNothingListedSaysAStoppedVideoStillCountsForAWhile() {
        // A profile Silo does not show the list to, or a stream this television closed a moment ago.
        val text = StartRefusal.atLimit(null, emptyList())
        assertTrue(text, "as many videos at once" in text)
        assertTrue(text, text.endsWith("Try again shortly."))
        assertEquals("A video", ActiveStream().line())
    }

    /** Silo's sign-in list showed six entries all reading "Fire TV Cube", for two televisions, with no app named. */
    @Test fun aTelevisionSignsInUnderItsOwnNameAndTheApps() {
        assertEquals("Fire TV Cube (Aurora)", deviceLabel("AFTGAZL", "Amazon", null, "Aurora"))
        assertEquals("Living Room (Aurora)", deviceLabel("AFTGAZL", "Amazon", "Living Room", "Aurora"))
        assertEquals("Fire TV (Aurora)", deviceLabel("AFTKA", "Amazon", "  ", "Aurora"))
        assertEquals("Sony BRAVIA 4K (Aurora)", deviceLabel("BRAVIA 4K", "sony", null, "Aurora"))
        // A name which already says the app is not said twice.
        assertEquals("Aurora den", deviceLabel("AFTR", "Amazon", "Aurora den", "Aurora"))
    }

    @Test fun aNameWithLettersAHeaderCannotCarryStillSignsIn() {
        // One accented letter or a curly apostrophe in a header fails the call it rides on: every call, here.
        val label = deviceLabel("AFTR", "Amazon", "Se\u00e1n\u2019s Fire TV \u2728", "Aurora")
        assertEquals("Sean's Fire TV (Aurora)", label)
        assertTrue(label.all { it.code in 0x20..0x7E })
        assertTrue(deviceLabel("AFTR", "Amazon", "x".repeat(200), "Aurora").length <= 120)
    }

    /** Surround turned into stereo is said, in the stream panel. Sound left alone says nothing. */
    @Test fun surroundTurnedIntoStereoIsSaid() {
        val note = SoundPick.stereoNote(fileChannels = 8, playedChannels = 2, delivery = "server_remux_progressive")
        assertTrue(note, note!!.startsWith("The server turned this file's 7.1 sound into stereo"))
        assertTrue(SoundPick.stereoNote(6, 2, "server_transcode_hls")!!.contains("5.1"))
        assertEquals(null, SoundPick.stereoNote(8, 2, SoundPick.ORIGINAL))
        assertEquals(null, SoundPick.stereoNote(6, 6, "server_remux_progressive"))
        assertEquals(null, SoundPick.stereoNote(2, 2, "server_remux_progressive"))
        assertEquals(null, SoundPick.stereoNote(null, 2, "server_remux_progressive"))
        assertEquals(null, SoundPick.stereoNote(6, null, "server_remux_progressive"))
    }
}
