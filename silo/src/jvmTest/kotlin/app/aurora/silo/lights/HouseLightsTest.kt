package app.aurora.silo.lights

import app.aurora.silo.OkHttpTransport
import app.aurora.silo.SiloJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** The lamps, against a small pretend Home Assistant and Hue bridge on this machine. No real lamp is asked. */
class HouseLightsTest {
    private val server = MockWebServer()
    private val seen = CopyOnWriteArrayList<Triple<String, String, String>>()
    private val scope = CoroutineScope(Dispatchers.Default)
    private var hookCode = 200
    private var slow = false
    private var pressed = false
    private var knows = true
    private var groupState = """{"name":"Lounge","lights":["1","2"],"type":"Room","state":{"all_on":false,"any_on":true},"action":{"on":true,"bri":180,"hue":8402}}"""
    private var minutes = 21 * 60

    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Before fun up() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                seen += Triple(request.method.orEmpty(), path, request.body?.utf8().orEmpty())
                if (slow) return MockResponse.Builder().headersDelay(5, TimeUnit.SECONDS).body("{}").build()
                return when {
                    path.startsWith("/api/webhook/") -> MockResponse.Builder().code(hookCode).build()
                    path == "/api" -> json(if (pressed) """[{"success":{"username":"key-of-the-house"}}]""" else """[{"error":{"type":101,"address":"","description":"link button not pressed"}}]""")
                    !knows -> json("""[{"error":{"type":1,"address":"/","description":"unauthorized user"}}]""")
                    path == "/api/key-of-the-house/groups" -> json("""{"1":{"name":"Lounge","type":"Room"},"2":{"name":"Attic","type":"Zone"},"3":{"name":"TV sync","type":"Entertainment"},"4":{"name":"","type":"Room"}}""")
                    path.endsWith("/action") -> json("""[{"success":{"/groups/1/action/on":true}}]""")
                    path.startsWith("/api/key-of-the-house/groups/") -> json(groupState)
                    path == "/" -> json("""[{"id":"001788fffe000000","internalipaddress":"192.168.1.20","port":443},{"id":"x","internalipaddress":"8.8.8.8"}]""")
                    else -> json("{}", 404)
                }
            }
        }
        server.start()
    }

    @After fun down() { scope.cancel(); server.close() }

    private val base get() = "http://127.0.0.1:${server.port}"
    private fun lights(setup: LightsSetup, timeout: Long = LightRules.TIMEOUT_MS) =
        HouseLights(OkHttpTransport(OkHttpClient.Builder().callTimeout(timeout, TimeUnit.MILLISECONDS).build()), scope, { setup }, { minutes }, timeout)
    private fun ha(sendTitle: Boolean = false) = LightsSetup(ha = true, haAddress = base, haHook = "film-night", sendTitle = sendTitle)
    private fun hue(level: String = "off") = LightsSetup(hue = true, hueBridge = "127.0.0.1:${server.port}", hueUser = "key-of-the-house", hueGroup = "1", filmLevel = level)

    // ---------------------------------------------------------------- Home Assistant

    @Test fun eachEventIsPostedToTheWebhookAsJson() = runBlocking {
        val l = lights(ha())
        for (e in LightEvent.entries) assertTrue(l.deliver(e, "The Long Harbour", "film"))
        assertEquals(List(5) { "POST" }, seen.map { it.first })
        assertEquals(setOf("/api/webhook/film-night"), seen.map { it.second }.toSet())
        assertEquals(listOf("play", "pause", "resume", "credits", "stop"), seen.map { SiloJson.parseToJsonElement(it.third).let { j -> (j as kotlinx.serialization.json.JsonObject)["event"].toString().trim('"') } })
        assertEquals("""{"event":"play","title":"","kind":"film"}""", seen[0].third)
        assertNull(l.trouble.value)
    }

    @Test fun theTitleGoesOnlyWhenAskedFor() = runBlocking {
        lights(ha(sendTitle = true)).deliver(LightEvent.Play, "Tidewater \"S1:E4\"", "episode")
        assertEquals("""{"event":"play","title":"Tidewater \"S1:E4\"","kind":"episode"}""", seen.single().third)
        assertFalse(LightRules.body(LightEvent.Pause, "Secret Film", "film", sendTitle = false).contains("Secret"))
    }

    @Test fun nothingIsSentUntilItIsSetUp() = runBlocking {
        assertTrue(lights(LightsSetup()).deliver(LightEvent.Play, "x", "film"))
        assertTrue(lights(ha().copy(ha = false)).deliver(LightEvent.Play, "x", "film"))
        assertTrue(lights(ha().copy(haHook = "")).deliver(LightEvent.Play, "x", "film"))
        lights(LightsSetup()).send(LightEvent.Play, "x", "film")
        assertTrue(seen.isEmpty())
        assertFalse(LightsSetup().any)
    }

    @Test fun aRefusedWebhookLeavesALineForSettings() = runBlocking {
        hookCode = 404
        val l = lights(ha())
        assertFalse(l.deliver(LightEvent.Play, "x", "film"))
        assertEquals("Home Assistant refused the webhook. Check its ID at 21:00.", l.trouble.value)
        hookCode = 200
        assertTrue(l.deliver(LightEvent.Pause, "x", "film"))
        assertNull("gone once a call goes through", l.trouble.value)
    }

    @Test fun aSlowHouseNeverHoldsTheFilm() = runBlocking {
        slow = true
        val l = lights(ha(), timeout = 300)
        val began = System.nanoTime()
        l.send(LightEvent.Play, "x", "film")
        assertTrue("send returns at once", (System.nanoTime() - began) / 1_000_000 < 100)
        val t = System.nanoTime()
        assertFalse(l.deliver(LightEvent.Pause, "x", "film"))
        val took = (System.nanoTime() - t) / 1_000_000
        assertTrue("gave up after the timeout, not the server's five seconds: $took ms", took in 250..2_000)
        assertTrue(l.trouble.value.orEmpty(), l.trouble.value!!.startsWith("Home Assistant did not answer at "))
        assertEquals(2_000L, LightRules.TIMEOUT_MS)
    }

    @Test fun eventsArriveInTheOrderTheyWereSent() {
        val l = lights(ha())
        listOf(LightEvent.Play, LightEvent.Pause, LightEvent.Resume, LightEvent.Stop).forEach { l.send(it, "x", "film") }
        val until = System.currentTimeMillis() + 5_000
        while (seen.size < 4 && System.currentTimeMillis() < until) Thread.sleep(20)
        assertEquals(listOf("play", "pause", "resume", "stop"), seen.map { Regex("\"event\":\"(\\w+)\"").find(it.third)!!.groupValues[1] })
    }

    @Test fun outsideTheChosenHoursTheLampsAreLeftAlone() = runBlocking {
        val l = lights(ha().copy(hours = true))
        minutes = 12 * 60
        assertTrue(l.deliver(LightEvent.Play, "x", "film")); assertTrue(l.deliver(LightEvent.Pause, "x", "film")); assertTrue(l.deliver(LightEvent.Stop, "x", "film"))
        assertTrue("noon: nothing sent, and nothing to put back", seen.isEmpty())
        minutes = 23 * 60
        l.deliver(LightEvent.Play, "x", "film")
        minutes = 6 * 60 + 5
        l.deliver(LightEvent.Pause, "x", "film")
        l.deliver(LightEvent.Stop, "x", "film")
        assertEquals("a film which ran past the hours still gets its lamps back", listOf("play", "stop"), seen.map { Regex("\"event\":\"(\\w+)\"").find(it.third)!!.groupValues[1] })
    }

    @Test fun hoursRunOverMidnight() {
        val s = LightsSetup(hours = true)
        assertEquals("18:00", s.from); assertEquals("06:00", s.to)
        assertTrue(LightRules.within(s, 18 * 60)); assertTrue(LightRules.within(s, 23 * 60 + 59)); assertTrue(LightRules.within(s, 0)); assertTrue(LightRules.within(s, 5 * 60 + 59))
        assertFalse(LightRules.within(s, 6 * 60)); assertFalse(LightRules.within(s, 17 * 60 + 59))
        val day = s.copy(from = "09:00", to = "17:30")
        assertTrue(LightRules.within(day, 9 * 60)); assertFalse(LightRules.within(day, 17 * 60 + 30)); assertFalse(LightRules.within(day, 8 * 60))
        assertTrue("the same time twice is the whole day", LightRules.within(s.copy(from = "20:00", to = "20:00"), 3))
        assertTrue("hours nobody can read do not switch the lamps off for good", LightRules.within(s.copy(from = "late"), 3))
        assertTrue(LightRules.within(s.copy(hours = false), 12 * 60))
        assertEquals(1110, LightRules.minutes("18:30")); assertNull(LightRules.minutes("24:00")); assertNull(LightRules.minutes("6pm")); assertNull(LightRules.minutes("18:30:00"))
        assertEquals(48, LightRules.TIMES.size); assertTrue(LightRules.TIMES.all { LightRules.minutes(it) != null })
    }

    @Test fun theWebhookAddressIsMadeWholeAndKeptAtHome() {
        assertEquals("http://homeassistant.local:8123/api/webhook/film-night", LightRules.hookUrl(" homeassistant.local:8123/ ", "film-night"))
        assertEquals("http://192.168.1.5:8123/api/webhook/a-b", LightRules.hookUrl("http://192.168.1.5:8123", "a-b"))
        assertEquals("https://my.house.example/api/webhook/x_1", LightRules.hookUrl("https://my.house.example", "x_1"))
        assertNull("plain http across the internet would show the webhook to anyone on the way", LightRules.hookUrl("http://my.house.example", "x"))
        assertNull(LightRules.hookUrl("", "x")); assertNull(LightRules.hookUrl("ftp://nas.local", "x")); assertNull(LightRules.hookUrl("home assistant", "x"))
        assertNull(LightRules.hookUrl("homeassistant.local:8123", "")); assertNull(LightRules.hookUrl("homeassistant.local:8123", "a/b"))
        assertEquals("Outside your home network, use the https address.", LightRules.hookTrouble("http://my.house.example", "x"))
        assertNull(LightRules.hookTrouble("homeassistant.local:8123", "x"))
        assertNotNull(LightRules.hookTrouble("", "x")); assertNotNull(LightRules.hookTrouble("nas.local", ""))
    }

    // ---------------------------------------------------------------- Philips Hue

    @Test fun theBridgeLetsTheAppInOnceItsButtonIsPressed() = runBlocking {
        val l = lights(LightsSetup())
        assertEquals(HuePair.PressButton, l.pair("127.0.0.1:${server.port}", "Aurora", "Living room TV"))
        pressed = true
        assertEquals(HuePair.Paired("key-of-the-house"), l.pair("127.0.0.1:${server.port}", "Aurora", "Living room TV"))
        assertEquals(Triple("POST", "/api", """{"devicetype":"Aurora#Living room TV"}"""), seen.last())
        assertEquals("an address outside the house is never asked", HuePair.NotHome, l.pair("8.8.8.8", "a", "b"))
        assertEquals(2, seen.size)
        assertEquals("the lengths the bridge takes: 20 and 19", "A_very_long_name_of#Grandmothers televi", LightRules.deviceType("A very long name of an app", "Grandmother's television"))
    }

    @Test fun noAnswerFromTheBridgeIsSaid() = runBlocking {
        slow = true
        assertEquals(HuePair.NoAnswer, lights(LightsSetup(), timeout = 300).pair("127.0.0.1:${server.port}", "a", "b"))
    }

    @Test fun roomsAndZonesAreOfferedWithEveryLampFirst() = runBlocking {
        val rooms = lights(LightsSetup()).rooms("127.0.0.1:${server.port}", "key-of-the-house")
        assertEquals(listOf(HueRoom("0", "All lights"), HueRoom("2", "Attic"), HueRoom("1", "Lounge")), rooms)
        knows = false
        assertNull(lights(LightsSetup()).rooms("127.0.0.1:${server.port}", "key-of-the-house"))
    }

    @Test fun findMyBridgeKeepsOnlyAddressesInTheHouse() = runBlocking {
        // The real service is https://discovery.meethue.com: its answer's form is read here from the pretend one.
        val a = OkHttpTransport(OkHttpClient()).send(app.aurora.silo.SiloRequest("GET", "$base/", emptyList())).use { SiloJson.parseToJsonElement(it.string()) }
        val ips = (a as kotlinx.serialization.json.JsonArray).mapNotNull { ((it as kotlinx.serialization.json.JsonObject)["internalipaddress"] as? kotlinx.serialization.json.JsonPrimitive)?.content }.filter { LightRules.bridgeUrl(it) != null }
        assertEquals(listOf("192.168.1.20"), ips)
        assertEquals("https://discovery.meethue.com", LightRules.DISCOVERY)
    }

    @Test fun aFilmDimsTheRoomAndPutsItBackAsItWas() = runBlocking {
        val l = lights(hue())
        assertTrue(l.deliver(LightEvent.Play, "x", "film"))
        assertTrue(l.deliver(LightEvent.Pause, "x", "film"))
        assertTrue(l.deliver(LightEvent.Resume, "x", "film"))
        assertTrue(l.deliver(LightEvent.Credits, "x", "film"))
        assertTrue(l.deliver(LightEvent.Stop, "x", "film"))
        assertEquals(listOf(
            Triple("GET", "/api/key-of-the-house/groups/1", ""),
            Triple("PUT", "/api/key-of-the-house/groups/1/action", """{"on":false,"transitiontime":20}"""),
            Triple("PUT", "/api/key-of-the-house/groups/1/action", """{"on":true,"bri":127,"transitiontime":10}"""),
            Triple("PUT", "/api/key-of-the-house/groups/1/action", """{"on":false,"transitiontime":20}"""),
            Triple("PUT", "/api/key-of-the-house/groups/1/action", """{"on":true,"bri":180,"transitiontime":20}"""),
            Triple("PUT", "/api/key-of-the-house/groups/1/action", """{"on":true,"bri":180,"transitiontime":20}"""),
        ), seen.toList())
        seen.clear()
        l.deliver(LightEvent.Play, "x", "film")
        assertEquals("the next film reads the room again", "GET", seen.first().first)
    }

    @Test fun aDarkRoomStaysDarkAndALowGlowIsAChoice() = runBlocking {
        val l = lights(hue("low"))
        l.deliver(LightEvent.Play, "x", "film")
        assertEquals("""{"on":true,"bri":25,"transitiontime":20}""", seen.last().third)
        l.deliver(LightEvent.Stop, "x", "film")
        seen.clear()
        groupState = """{"name":"Lounge","state":{"all_on":false,"any_on":false},"action":{"on":false,"bri":180}}"""
        l.deliver(LightEvent.Play, "x", "film")
        assertEquals("a film does not turn lamps on", """{"on":false,"transitiontime":20}""", seen.last().third)
        l.deliver(LightEvent.Pause, "x", "film")
        assertEquals("a pause brings light to find the door by", """{"on":true,"bri":127,"transitiontime":10}""", seen.last().third)
        l.deliver(LightEvent.Stop, "x", "film")
        assertEquals("and the room is dark again afterwards", """{"on":false,"transitiontime":20}""", seen.last().third)
    }

    @Test fun aBridgeWhichForgotTheAppSaysSoAndTouchesNoLamp() = runBlocking {
        knows = false
        val l = lights(hue())
        assertFalse(l.deliver(LightEvent.Play, "x", "film"))
        assertEquals("The Hue bridge no longer knows this app. Pair it again at 21:00.", l.trouble.value)
        assertTrue(seen.none { it.first == "PUT" })
    }

    @Test fun aRoomWhichCannotBeReadIsLeftAlone() = runBlocking {
        groupState = "[]"
        val l = lights(hue())
        assertFalse(l.deliver(LightEvent.Play, "x", "film"))
        assertTrue("no lamp goes off which could not be put back", seen.none { it.first == "PUT" })
    }

    @Test fun theBridgeIsOnlyEverAnAddressInTheHouse() {
        assertEquals("http://192.168.1.20", LightRules.bridgeUrl(" 192.168.1.20 "))
        assertEquals("http://192.168.1.20", LightRules.bridgeUrl("https://192.168.1.20/"))
        assertEquals("http://philips-hue.local", LightRules.bridgeUrl("philips-hue.local"))
        assertNull(LightRules.bridgeUrl("8.8.8.8")); assertNull(LightRules.bridgeUrl("bridge.example.com")); assertNull(LightRules.bridgeUrl(""))
        assertNull(LightRules.bridgeUrl("192.168.1.20/api/x")); assertNull(LightRules.bridgeUrl("user@192.168.1.20"))
        assertFalse(hue().copy(hueBridge = "8.8.8.8").hueReady); assertFalse(hue().copy(hueUser = "").hueReady); assertTrue(hue().hueReady)
    }

    @Test fun whatIsSetUpReadsBack() {
        val s = hue("low").copy(ha = true, haAddress = "nas.local:8123", haHook = "h", sendTitle = true, hours = true, from = "19:30")
        assertEquals(s, LightsSetup.decode(s.encode()))
        assertEquals(LightsSetup(), LightsSetup.decode(null)); assertEquals(LightsSetup(), LightsSetup.decode("{broken"))
        assertFalse("everything is off until somebody sets it up", LightsSetup().ha || LightsSetup().hue || LightsSetup().sendTitle || LightsSetup().hours)
    }

    // ---------------------------------------------------------------- which event follows

    @Test fun aFilmSaysEachThingOnce() {
        val s = LightSteps()
        assertNull("not started yet", s.next(wantsPlay = false, inCredits = false))
        assertEquals(LightEvent.Play, s.next(true, false))
        assertNull("still playing, or buffering", s.next(true, false))
        assertEquals(LightEvent.Pause, s.next(false, false)); assertNull(s.next(false, false))
        assertEquals(LightEvent.Resume, s.next(true, false))
        assertEquals(LightEvent.Credits, s.next(true, true)); assertNull(s.next(true, true))
        assertNull("a pause in the credits leaves the lamps up", s.next(false, true))
        assertEquals("wound back into the film", LightEvent.Resume, s.next(true, false))
        assertEquals(LightEvent.Credits, s.next(true, true))
        assertEquals(LightEvent.Stop, s.stop()); assertNull("said once", s.stop())
        assertNull("a film nobody started says nothing when it closes", LightSteps().stop())
        assertEquals("the next film begins anew", LightEvent.Play, s.next(true, false))
    }
}
