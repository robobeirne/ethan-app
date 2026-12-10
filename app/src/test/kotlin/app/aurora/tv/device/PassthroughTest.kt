package app.aurora.tv.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PassthroughTest {
    @Test fun ac3StopsAt51AndOthersAt71() {
        val e = DeviceCapabilities.passthroughEntries(listOf("ac3", "eac3", "truehd"), maxChannels = 8).associateBy { it.codec }
        assertEquals(6, e.getValue("ac3").channelCounts.max())
        assertTrue("5.1" in e.getValue("ac3").layouts)
        assertFalse("7.1" in e.getValue("ac3").layouts)
        assertEquals(8, e.getValue("truehd").channelCounts.max())
        assertTrue("7.1" in e.getValue("eac3").layouts)
    }

    @Test fun aStereoSinkCapsEveryCodec() {
        val e = DeviceCapabilities.passthroughEntries(listOf("eac3"), maxChannels = 2).single()
        assertEquals(listOf(1, 2), e.channelCounts)
        assertEquals(listOf("mono", "stereo", "2.0"), e.layouts)
    }
}
