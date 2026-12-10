package app.aurora.tv.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeServerTest {
    @Test fun internetAddressGetsHttps() {
        assertEquals("https://silo.example.com", normalizeServer("silo.example.com"))
        assertEquals("https://silo.example.com", normalizeServer("  silo.example.com/ "))
        assertEquals("https://silo.example.com:8443", normalizeServer("silo.example.com:8443"))
    }

    @Test fun homeAddressGetsHttp() {
        assertEquals("http://192.168.1.20:8096", normalizeServer("192.168.1.20:8096"))
        assertEquals("http://silo.local:8096", normalizeServer("silo.local:8096"))
        assertEquals("http://nas", normalizeServer("nas"))
    }

    @Test fun typedSchemeIsKept() {
        assertEquals("http://silo.example.com", normalizeServer("http://silo.example.com"))
        assertEquals("https://192.168.1.20", normalizeServer("https://192.168.1.20/"))
    }
}
