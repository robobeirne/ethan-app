package app.aurora.tv.player

import app.aurora.silo.SourceDescriptor
import app.aurora.tv.ui.player.DisplayMatch
import app.aurora.tv.ui.player.DisplayMatch.Mode
import app.aurora.tv.ui.player.FireTvCodecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayMatchTest {
    // A typical 4K TV behind a Fire TV Stick 4K.
    private val modes = listOf(
        Mode(1, 2160, 60f), Mode(2, 2160, 59.94f), Mode(3, 2160, 50f), Mode(4, 2160, 30f), Mode(5, 2160, 29.97f),
        Mode(6, 2160, 25f), Mode(7, 2160, 24f), Mode(8, 2160, 23.976f),
        Mode(9, 1080, 60f), Mode(10, 1080, 50f), Mode(11, 1080, 24f), Mode(12, 1080, 23.976f),
    )
    private val home = modes.first()

    @Test fun filmRateGetsItsOwnModeNot24() {
        assertEquals(8, DisplayMatch.pick(modes, home, 23.976f, 2160, false)?.id)
        assertEquals(7, DisplayMatch.pick(modes, home, 24f, 2160, false)?.id)
    }

    @Test fun pal25PrefersTheSmallestMultiple() {
        assertEquals(6, DisplayMatch.pick(modes, home, 25f, null, false)?.id)
        assertEquals(3, DisplayMatch.pick(modes.filter { it.hz != 25f }, home, 25f, null, false)?.id)
    }

    @Test fun ntscVideoMatches5994() {
        assertEquals(5, DisplayMatch.pick(modes, home, 29.97f, null, false)?.id)
        assertEquals(2, DisplayMatch.pick(modes.filter { it.id != 5 }, home, 29.97f, null, false)?.id)
    }

    @Test fun nearRateBeatsNoneWhenTheTvLacksTheExactOne() {
        val no23 = modes.filter { it.hz != 23.976f }
        assertEquals(7, DisplayMatch.pick(no23, home, 23.976f, 2160, false)?.id) // 24 Hz: one repeat every 42 s, not 3:2
    }

    @Test fun nothingChangesWhenTheCurrentModeFits() {
        assertNull(DisplayMatch.pick(modes, home, 60f, null, false))
        assertNull(DisplayMatch.pick(modes, home, 30f, null, false)) // 60 is an exact multiple of 30: no blink
    }

    @Test fun resolutionFollowsTheVideoWhenAsked() {
        assertEquals(12, DisplayMatch.pick(modes, home, 23.976f, 1080, true)?.id)
        assertEquals(8, DisplayMatch.pick(modes, home, 23.976f, 1080, false)?.id)
        assertEquals(8, DisplayMatch.pick(modes, home, 23.976f, 1600, true)?.id) // between sizes: the next one up
    }

    @Test fun unknownRateLeavesTheTvAlone() {
        assertNull(DisplayMatch.pick(modes, home, 0f, null, false))
        assertNull(DisplayMatch.pick(listOf(Mode(1, 2160, 60f)), Mode(1, 2160, 60f), 23.976f, null, false))
    }
}

class FireTvCodecsTest {
    @Test fun profile7AlwaysPlaysAsHdr10() {
        assertNotNull(FireTvCodecs.avoidDolbyVision(SourceDescriptor(dolbyVisionProfile = 7), model = "AFTKRT"))
        assertNotNull(FireTvCodecs.avoidDolbyVision(SourceDescriptor(dolbyVisionProfile = 7), model = "AFTGAZL"))
    }

    @Test fun hybridHdr10PlusOnlyOnAffectedSticks() {
        val hybrid = SourceDescriptor(dolbyVisionProfile = 8, hdr10Plus = true)
        assertNotNull(FireTvCodecs.avoidDolbyVision(hybrid, model = "AFTKM"))
        assertNotNull(FireTvCodecs.avoidDolbyVision(hybrid, model = "aftka"))
        assertNull(FireTvCodecs.avoidDolbyVision(hybrid, model = "AFTGAZL")) // Cube 3rd gen
    }

    @Test fun plainDolbyVisionUsesTheDolbyDecoder() {
        assertNull(FireTvCodecs.avoidDolbyVision(SourceDescriptor(dolbyVisionProfile = 8), model = "AFTKM"))
        assertNull(FireTvCodecs.avoidDolbyVision(SourceDescriptor(dolbyVisionProfile = 5, hdr10Plus = false), model = "AFTKM"))
        assertNull(FireTvCodecs.avoidDolbyVision(SourceDescriptor(), model = "AFTKM"))
        assertNull(FireTvCodecs.avoidDolbyVision(null, model = "AFTKM"))
    }
}
