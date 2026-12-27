package app.aurora.tv

import app.aurora.silo.CalendarEvent
import app.aurora.tv.ui.components.Faces
import app.aurora.tv.ui.screens.PinTries
import app.aurora.tv.ui.screens.episodeName
import app.aurora.tv.ui.screens.heroWhen
import app.aurora.tv.ui.screens.shareArt
import app.aurora.tv.ui.screens.wholeRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** The small rules behind the PIN pads, the household's faces, the phone sign-in and the pages of a profile, without a screen. */
class PinsAndFacesTest {
    @Test fun fourWrongPinsAreFreeAndTheFifthClosesThePad() {
        var saved = ""
        repeat(4) { saved = PinTries.wrong(saved, 1_000) }
        assertEquals("four mistakes cost nothing", 0L, PinTries.left(saved, 1_000))
        saved = PinTries.wrong(saved, 1_000)
        assertEquals(60_000L, PinTries.left(saved, 1_000))
        assertEquals(0L, PinTries.left(saved, 61_000))
        saved = PinTries.wrong(saved, 70_000)
        assertEquals("after a pause each one costs five minutes", 300_000L, PinTries.left(saved, 70_000))
        assertTrue("a clock set back shuts nobody out for longer", PinTries.left(saved, 0) <= PinTries.NEXT_MS)
        assertEquals(0L, PinTries.left("", 5)); assertEquals(0L, PinTries.left("rubbish", 5))
    }

    @Test fun aPauseReadsLikeSpeech() {
        assertEquals("1 minute", PinTries.words(60_000)); assertEquals("5 minutes", PinTries.words(300_000)); assertEquals("5 minutes", PinTries.words(241_000))
        assertEquals("48 seconds", PinTries.words(47_200)); assertEquals("1 second", PinTries.words(300))
    }

    @Test fun everyFaceKeepsItsColourAndNoTwoShareOneWhileThereAreEnough() {
        val four = Faces.deal(emptyMap(), listOf("a", "b", "c", "d"))
        assertEquals(4, four.values.toSet().size)
        val more = Faces.deal(four, listOf("d", "e", "a", "f", "g"))
        four.forEach { (id, c) -> assertEquals("$id keeps its colour", c, more[id]) }
        assertEquals("the seventh shares, no colour is left out", Faces.colours.size, more.values.toSet().size)
        assertEquals(mapOf("p=1" to 2, "q" to 0), Faces.read("p=1=2;q=0;broken"))
    }

    @Test fun everyTileGetsAPictureAndNoneHangsTwiceWhileThereAreEnough() {
        assertEquals(listOf("x", "p", "y", "q"), shareArt(listOf("x", null, "y", null), listOf("x", "p", "p", "q")))
        assertEquals("a second x gives way", listOf("x", "p"), shareArt(listOf("x", "x"), listOf("p")))
        assertEquals("a small library shares", listOf("p", "p", "p"), shareArt(listOf(null, null, null), listOf("p")))
        assertEquals(listOf(null), shareArt(listOf(null), emptyList()))
    }

    @Test fun picksFillWholeRowsOfThree() {
        assertEquals(listOf(0, 1, 2, 3, 3, 6, 6, 9, 9), listOf(0, 1, 2, 3, 5, 6, 7, 9, 20).map(::wholeRows))
    }

    @Test fun theHeroSaysTheDayAsPeopleDo() {
        val today = LocalDate.of(2026, 12, 9)
        fun at(iso: String?) = CalendarEvent("e", "episode", "Lowtide", airAt = iso, seasonNumber = 4, episodeNumber = 1)
        val zone = java.util.TimeZone.getDefault(); java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"))
        try {
            assertEquals("Tonight at 20:00", heroWhen("2026-12-09", at("2026-12-09T20:00:00Z"), today))
            assertEquals("Today at 09:30", heroWhen("2026-12-09", at("2026-12-09T09:30:00Z"), today))
            assertEquals("Tomorrow", heroWhen("2026-12-10", at(null), today))
        } finally { java.util.TimeZone.setDefault(zone) }
        assertNull("the title is not said twice", episodeName(at(null).copy(episodeTitle = "Low Tide")))
        assertEquals("Slack Water", episodeName(at(null).copy(episodeTitle = "Slack Water")))
    }

    /** RFC 8439, section 2.4.2's key, with this app's own counter and message number both zero: the first block of the all-zero key. */
    @Test fun theCipherIsChaCha20() {
        val out = ChaCha.apply(ByteArray(32), 0, ByteArray(64))
        assertEquals("76b8e0ada0f13d90405d6ae55386bd28bdd219b8a08ded1aa836efcc8b770dc7da41597c5157488d7724e03fb8d84a376a43b8f41518a11cc387b669b2ee6586", PhoneKeys.hex(out))
        // The phone's own script makes these bytes from the same key and message, past the first block.
        val twice = ChaCha.apply(ByteArray(32) { (it + 130).toByte() }, 7_654_321, ChaCha.apply(ByteArray(32), 0, ByteArray(200)))
        assertEquals("6334d2af66c005089b74d109ce42917fedabb49e09ae9ceab748143bcc03ef096812b3935040ee761f7297f7f771b1e15cb734d10f7815f779b3e2f20c2aaf114727d88d08419a78", PhoneKeys.hex(twice).drop(256))
        val key = ByteArray(32) { it.toByte() }; val text = ByteArray(200) { (it * 7).toByte() }
        assertTrue("the same call turns it back", ChaCha.apply(key, 3, ChaCha.apply(key, 3, text)).contentEquals(text))
    }

    @Test fun aPhoneSignsInAndNothingReadableCrossesTheNetwork() {
        val keys = PhoneKeys("Test", signIn = true)
        val url = keys.start("127.0.0.1")
        assertNotNull(url)
        try {
            val secret = PhoneKeys.unhex(url!!.substringAfter('#'))!!
            assertEquals(32, secret.size)
            val base = url.substringBefore('#')
            fun get(u: String): Pair<Int, String> = (URL(u).openConnection() as HttpURLConnection).run { responseCode to (runCatching { inputStream.bufferedReader().readText() }.getOrDefault("")) }
            val page = get(base)
            assertEquals(200, page.first)
            assertTrue("a username and a password are asked for", page.second.contains("type=\"password\""))
            assertTrue("the page never holds the key", !page.second.contains(url.substringAfter('#')))
            val said = "sam\np4ss word é".toByteArray()
            val frame = ByteArray(PhoneKeys.FRAME).also { it[0] = said.size.toByte(); said.copyInto(it, 1) }
            val sent = PhoneKeys.hex(ChaCha.apply(secret, 1, frame))
            assertEquals(204, get(base.replace("/?", "/s?") + "&n=1&q=$sent").first)
            assertEquals("sam" to "p4ss word é", keys.login.value)
            assertEquals("a wrong key says no", 400, get(base.replace("/?", "/s?") + "&n=1&q=ff").first)
        } finally { keys.stop() }
    }

    @Test fun aKeyFromAPhoneIsAskedForByNameAndCrossesEncrypted() {
        val keys = PhoneKeys("Test", signIn = true, secretName = "MDBList key")
        val url = keys.start("127.0.0.1")!!
        try {
            val secret = PhoneKeys.unhex(url.substringAfter('#'))!!
            val base = url.substringBefore('#')
            fun get(u: String): Pair<Int, String> = (URL(u).openConnection() as HttpURLConnection).run { responseCode to (runCatching { inputStream.bufferedReader().readText() }.getOrDefault("")) }
            val page = get(base).second
            assertTrue(page.contains("<h1>MDBList key</h1>") && page.contains("<label for=\"p\">MDBList key</label>"))
            assertTrue("no word of an account", "Username" !in page && "Password" !in page && "Silo" !in page)
            assertTrue("the script finds both its boxes", page.contains("id=\"u\" type=\"hidden\"") && page.contains("id=\"p\""))
            val said = "\nabc123".toByteArray()
            val frame = ByteArray(PhoneKeys.FRAME).also { it[0] = said.size.toByte(); said.copyInto(it, 1) }
            assertEquals(204, get(base.replace("/?", "/s?") + "&n=1&q=" + PhoneKeys.hex(ChaCha.apply(secret, 1, frame))).first)
            assertEquals("" to "abc123", keys.login.value)
        } finally { keys.stop() }
    }
}
