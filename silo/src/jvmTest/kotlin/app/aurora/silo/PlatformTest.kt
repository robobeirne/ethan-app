package app.aurora.silo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

/** The shared core's own helpers give what the Java calls they replaced gave. */
class PlatformTest {
    @Test fun fixedMatchesJavaFormat() {
        for (v in listOf(0.0, 0.05, 0.15, 0.25, 1.05, 2.345, 7.25, 9.95, 12.0, -1.25, -0.04, 1234.5678, 59.999)) {
            assertEquals("$v to 1", String.format(Locale.UK, "%.1f", v), fixed(v, 1))
            assertEquals("$v to 3", String.format(Locale.ROOT, "%.3f", v), fixed(v, 3))
        }
    }

    @Test fun urlEncodeMatchesUrlEncoder() {
        for (s in listOf("plain", "two words", "a+b&c=d/e?f#g", "Télé 1", "ñ ü ø 漢字", "100%", "*._-~!'()")) {
            assertEquals(s, java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20"), urlEncode(s))
        }
    }

    @Test fun schemeAndHostReadsServerAddresses() {
        assertEquals("https" to "media.example.org", schemeAndHost("https://media.example.org/api/v2/x?y=1"))
        assertEquals("http" to "192.168.1.20", schemeAndHost("http://192.168.1.20:8096/api/v2/x"))
        assertEquals("http" to "fd00::1", schemeAndHost("http://[fd00::1]:8096/api"))
        assertEquals("https" to "host", schemeAndHost("HTTPS://user@HOST/a"))
        assertNull(schemeAndHost("ftp://host/x"))
        assertNull(schemeAndHost("not a url"))
        assertNull(schemeAndHost("http:///nohost"))
    }

    @Test fun foldAccentsAndLanguageNames() {
        assertEquals("rte one", foldAccents("rté one"))
        assertEquals("French", languageName("fr"))
        assertEquals("Japan", countryName("JP"))
        assertEquals("fr", iso3Languages()["fra"])
        assertEquals("the code most video files use", "fr", iso3Languages()["fre"])
        assertEquals("de", iso3Languages()["ger"])
    }

    @Test fun sharedMapDropsTheOldestPastItsLimit() {
        val m = SharedMap<String, Int>(2)
        m["a"] = 1; m["b"] = 2; m["a"] = 3; m["c"] = 4
        assertNull(m["b"]); assertEquals(3, m["a"]); assertEquals(4, m["c"])
    }

    @Test fun randomIdsAreUuids() {
        val id = randomId()
        assertEquals(id, java.util.UUID.fromString(id).toString())
    }
}
