package app.aurora.phone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.aurora.silo.Item
import app.aurora.silo.lounge.DemoLines
import app.aurora.silo.lounge.Listen
import app.aurora.silo.lounge.Moment
import app.aurora.silo.lounge.Moments
import app.aurora.silo.lounge.Quotes
import app.aurora.touch.TouchTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 0.58 in the touch player: a moment saved and found again, a line found by a few letters, and the dark page of listen mode. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PlayerPlacesBase(private val device: String) {
    @get:Rule val rule = createComposeRule()

    private val state = ChromeState(
        title = "Night Signal", detail = "S1:E1  ·  First Light  ·  Ends 22:41", playing = true,
        positionMs = 1_234_000, durationMs = 3_100_000, bufferedMs = 1_500_000, episode = true, quality = "1080p", smallWindow = true,
    )
    private val film = Item("m7", type = "movie", title = "Night Signal")
    private val saved = listOf(Moments.of(film, 754.0, 1_000), Moments.of(film, 1_234.0, 2_000).copy(name = "The lamp goes out"))

    @androidx.compose.runtime.Composable
    private fun Film(content: @androidx.compose.runtime.Composable () -> Unit) = Box(Modifier.fillMaxSize().background(Color(0xFF14161C))) {
        app.aurora.touch.Art("demo:backdrop/7/Night Signal", "", Modifier.fillMaxSize()); content()
    }

    private fun words(t: String) = hasText(t, substring = true) or hasContentDescription(t, substring = true)
    private fun shows(t: String) = rule.onAllNodes(words(t)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(t: String) = rule.orPicture(this) { rule.waitUntilAtLeastOneExists(words(t), 10_000) }
    private fun tap(t: String) { rule.onAllNodes(words(t) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }
    private fun snap(name: String) {
        rule.waitForIdle(); repeat(4) { Thread.sleep(120); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }
        rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$device-058-$name.png")
    }

    /** Behind More stand the three new buttons, and a saved moment is a mark on the bar. */
    @Test fun moreHoldsSaveFindAndListen() {
        var panel by mutableStateOf<ChromePanel?>(null)
        var savedNow = 0; var listens = 0
        val s = state.copy(places = PlaceTools(save = { savedNow++ }, saved = 2, lines = true, listen = { listens++ }, ticks = listOf(0.24f, 0.4f)))
        rule.setContent { TouchTheme { Film { PlayerControls(s, true, ChromeActions()) { panel = it }; panel?.let { p -> PlayerPanel(p, s, ChromeActions(), { panel = it }, emptyList(), emptyList()) } } } }
        snap("moments-ticks")
        tap("More buttons"); assertEquals(ChromePanel.More, panel)
        for (w in listOf(Moments.SAVE, "Moments", Quotes.TITLE, Listen.LABEL)) assertTrue("$w is behind More: ${PanelFrom.rest}", w in PanelFrom.rest)
        waitFor(Moments.SAVE); snap("more")
        tap(Moments.SAVE); assertEquals(1, savedNow)
        panel = ChromePanel.More; rule.waitForIdle(); waitFor(Quotes.TITLE)
        tap(Quotes.TITLE); assertEquals(ChromePanel.Lines, panel)
        panel = ChromePanel.More; rule.waitForIdle(); waitFor("Listen")
        tap("Listen: the picture goes dark"); assertEquals(1, listens)
    }

    /** With the switches off, and in Simple mode, the player is as it was. */
    @Test fun withNothingOnMoreIsAsItWas() {
        var panel: ChromePanel? = null
        rule.setContent { TouchTheme { Film { PlayerControls(state.copy(places = PlaceTools()), true, ChromeActions()) { panel = it } } } }
        tap("More buttons"); assertEquals(ChromePanel.More, panel)
        // Upright, Next stands there too: nothing of 0.58 does.
        assertEquals(listOf("Quality", "Speed", "Sleep timer"), PanelFrom.rest - "Next")
    }

    /** The moments of what plays: a tap goes to five seconds before. */
    @Test fun aMomentPlaysFromFiveSecondsBefore() {
        var to = -1.0; var closed = false
        val desk = PlayerDesk(places = PlacesDesk(moments = saved, goTo = { to = it }))
        rule.setContent { TouchTheme { Film { PlayerPanel(ChromePanel.Moments, state, ChromeActions(), { if (it == null) closed = true }, emptyList(), emptyList(), desk) } } }
        waitFor("The lamp goes out"); waitFor("Moment at 12:34"); snap("moments-panel")
        tap("The lamp goes out"); assertEquals(1_229.0, to, 0.01)
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle(); assertTrue("the sheet closes", closed)
    }

    /** A few letters find a line. What is still to come waits behind one more line, and a tap goes to two seconds before. */
    @Test fun aLineIsFoundAndWhatComesLaterWaits() {
        val lines = DemoLines.of(film, 3_100.0)
        val now = lines[lines.size / 2].at + 1
        var to = -1.0; val held = ArrayList<Boolean>()
        val desk = PlayerDesk(places = PlacesDesk(nowS = { now }, goTo = { to = it }, lines = { LinesGot(lines) }, hold = { held += it }))
        rule.setContent { TouchTheme { Film { PlayerPanel(ChromePanel.Lines, state, ChromeActions(), {}, emptyList(), emptyList(), desk) } } }
        waitFor("Said last"); assertEquals("the film waits while a line is looked for", listOf(true), held)
        snap("lines-open")
        // "THE", with no care for capitals: lines on both sides of now.
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("THE ")
        waitFor("Said so far")
        val found = Quotes.search(lines, "THE ", now)
        assertTrue("the demo has such lines before and after", found.before.isNotEmpty() && found.later.isNotEmpty())
        val door = Quotes.laterLabel(found.later.size, false)
        waitFor(found.before.first().text); snap("lines-found")
        rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onLast().performScrollToNode(words(door)); waitFor(door)
        assertFalse("what comes later is not shown unasked", found.later.any { shows(it.text) && found.before.none { b -> b.text == it.text } })
        tap(door); waitFor(found.later.first().text); snap("lines-later")
        // The demo says some lines more than once: the tap takes the first of that wording on the sheet.
        val said = found.later.first().text
        tap(said); assertEquals((found.before + found.later).first { it.text == said }.at - 2.0, to, 0.01)
    }

    /** Picture subtitles or none: the sheet says what it needs and offers the subtitles. */
    @Test fun withoutTextSubtitlesItSaysSo() {
        var panel: ChromePanel? = ChromePanel.Lines
        val desk = PlayerDesk(places = PlacesDesk(lines = { LinesGot(null) }))
        rule.setContent { TouchTheme { Film { PlayerPanel(ChromePanel.Lines, state, ChromeActions(), { panel = it }, emptyList(), emptyList(), desk) } } }
        waitFor(Quotes.NEEDS); snap("lines-needs-text")
        tap("Sound and subtitles"); assertEquals(ChromePanel.Tracks, panel); assertFalse(PanelFrom.sound)
    }

    /** Listen mode: a dark page, three large buttons, the sleep timer and the way back. */
    @Test fun listenIsADarkPageWithLargeButtons() {
        val jumps = ArrayList<Int>(); var toggled = 0; var sleep = 0; var left = 0
        rule.setContent { TouchTheme { ListenLayer(state.copy(sleep = "28 minutes"), { 1_234_000 }, { jumps += it }, { toggled++ }, { sleep++ }) { left++ } } }
        waitFor("Night Signal"); snap("listen-page")
        for (n in listOf("Back 15 seconds", "Pause", "Forward 15 seconds")) {
            val b = rule.onAllNodes(hasContentDescription(n) and hasClickAction()).onFirst().getUnclippedBoundsInRoot()
            assertTrue("$n is large: $b", b.right - b.left >= 80.dp && b.bottom - b.top >= 80.dp)
        }
        tap("Back 15 seconds"); tap("Forward 15 seconds"); assertEquals(listOf(-15, 15), jumps)
        tap("Pause"); assertEquals(1, toggled)
        assertTrue(shows("20:34")); assertTrue(shows("Sleep timer: 28 minutes"))
        tap("Sleep timer"); assertEquals(1, sleep)
        tap(Listen.LEAVE); assertEquals(1, left)
        // The picture is gone: most of the page is black.
        val shot = rule.onAllNodes(isRoot()).onLast().pixels("build/outputs/roborazzi/$device-058-listen-page.png")
        var dark = 0; var all = 0
        for (x in 0 until shot.width step 16) for (y in 0 until shot.height step 16) { all++; val c = shot.getPixel(x, y); if (android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) < 60) dark++ }
        assertTrue("$dark of $all are dark", dark > all * 8 / 10)
    }
}

@Config(qualifiers = "w891dp-h411dp-land-xxhdpi", sdk = [34])
class PhonePlayerPlacesTest : PlayerPlacesBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletPlayerPlacesTest : PlayerPlacesBase("tablet")

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class UprightPlayerPlacesTest : PlayerPlacesBase("upright")

/** A house that takes notes: a Hue bridge at 192.168.1.20 whose button is [pressed] or not, and anything else answers 200. */
internal class FakeHouse(var pressed: Boolean = true, private val note: (String, String) -> Unit = { _, _ -> }) : app.aurora.silo.SiloTransport {
    override suspend fun send(request: app.aurora.silo.SiloRequest): app.aurora.silo.SiloResponse {
        note(request.method + " " + request.url, request.body?.decodeToString().orEmpty())
        val path = request.url.substringAfter("://").substringAfter('/', "")
        val body = when {
            request.url.startsWith("https://discovery.meethue.com") -> """[{"id":"x","internalipaddress":"192.168.1.20"}]"""
            path == "api" -> if (pressed) """[{"success":{"username":"house-key"}}]""" else """[{"error":{"type":101,"description":"link button not pressed"}}]"""
            path.endsWith("/groups") -> """{"1":{"name":"Lounge","type":"Room"},"2":{"name":"Kitchen","type":"Room"}}"""
            path.endsWith("/action") -> """[{"success":{}}]"""
            "/groups/" in path -> """{"state":{"any_on":true},"action":{"on":true,"bri":200}}"""
            else -> "{}"
        }
        return object : app.aurora.silo.SiloResponse {
            override val code = 200
            override fun header(name: String): String? = null
            override fun string() = body
            override fun read(buffer: ByteArray) = -1
            override fun close() = Unit
        }
    }
}

/** A player that is nothing but what the test says of it. */
private class FakePlayer {
    var wants = true; var state = Player.STATE_READY; var at = 600_000L; var length = 3_000_000L
    val seeks = ArrayList<Long>()
    val player: Player = java.lang.reflect.Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, m, args ->
        when (m.name) {
            "getPlayWhenReady" -> wants
            "getPlaybackState" -> state
            "isPlaying" -> wants && state == Player.STATE_READY
            "getCurrentPosition" -> at
            "getDuration" -> length
            "pause" -> { wants = false; null }
            "play" -> { wants = true; null }
            "seekTo" -> { (args?.lastOrNull() as? Long)?.let { seeks += it; at = it }; null }
            "hashCode" -> 58
            "equals" -> false
            "toString" -> "FakePlayer"
            else -> when (m.returnType) { java.lang.Boolean.TYPE -> false; java.lang.Integer.TYPE -> 0; java.lang.Long.TYPE -> 0L; java.lang.Float.TYPE -> 0f; else -> null }
        }
    } as Player
}

/** The rules of listen mode and of the lamps as the player itself follows them, with a player and lamps that only take notes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerExtrasTest {
    private val graph get() = (RuntimeEnvironment.getApplication() as PhoneApp).graph
    private val fake = FakePlayer()
    private val film = Item("m7", type = "movie", title = "Night Signal")
    private var over = false; private var credits = false; private var next = false; private var parked = 0; private var incognito = false; private var waits = false
    private val said = ArrayList<String>(); private val sought = ArrayList<Long>(); private val keepOn = ArrayList<Boolean>()
    private val asked = java.util.Collections.synchronizedList(ArrayList<Pair<String, String>>())

    private fun extras(): PlayerExtras {
        PhoneLights.transport = FakeHouse { url, body -> asked += url to body }
        graph.demo = true; graph.store.profile = app.aurora.silo.Profile("p1", "Alex", isPrimary = true)
        val activity = Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        return PlayerExtras(activity, graph, ExtrasHost(
            player = { fake.player }, item = { film }, incognito = { incognito }, offsetMs = { 0 }, seekTo = { sought += it }, say = { said += it },
            side = { emptyList() }, shown = { null }, kept = { emptyList() }, over = { over }, inCredits = { credits }, hasNext = { next },
            sleepAtEnd = { false }, asksStill = { false }, waits = { waits }, park = { parked++ }, session = { null }, panel = {}, keepOn = { keepOn += it }, small = {},
        ))
    }

    private fun waitForAsks(n: Int) { val until = System.currentTimeMillis() + 5_000; while (asked.size < n && System.currentTimeMillis() < until) Thread.sleep(20) }

    @org.junit.After fun away() { PhoneLights.transport = null; app.aurora.touch.LightsKeep.change(graph) { app.aurora.silo.lights.LightsSetup() }; app.aurora.touch.MomentShelf.of(graph).all.forEach { app.aurora.touch.MomentShelf.remove(it.id) } }

    @Test fun saveThisMomentKeepsThePlaceAndSaysSo() {
        val x = extras()
        assertEquals(0, x.tools(3_000_000)!!.saved)
        x.tools(3_000_000)!!.save!!()
        assertEquals(listOf("Saved: Moment at 10:00"), said)
        val tools = x.tools(3_000_000)!!
        assertEquals(1, tools.saved); assertEquals(listOf(0.2f), tools.ticks)
        // Its list goes there, five seconds before, through the seek that offers the way back.
        val desk = x.desk(); assertEquals(1, desk.moments.size); desk.goTo(Moments.startAt(desk.moments.single()))
        assertEquals(listOf(595_000L), sought)
    }

    @Test fun simpleModeAndTheSwitchesTakeTheButtonsAway() {
        val x = extras(); val shelf = app.aurora.touch.MomentShelf.of(graph)
        shelf.chooseMoments(false); shelf.chooseLines(false); shelf.chooseListen(false)
        val t = x.tools(3_000_000)!!
        assertNull(t.save); assertFalse(t.lines); assertNull(t.listen); assertTrue(t.ticks.isEmpty())
        shelf.chooseMoments(true); shelf.chooseLines(true); shelf.chooseListen(true)
        assertNotNull(x.tools(3_000_000)!!.listen)
    }

    @Test fun withNoLampsSetUpNothingIsAsked() {
        val x = extras(); repeat(4) { x.tick() }; fake.wants = false; x.tick(); x.close()
        Thread.sleep(200); assertTrue("nothing leaves the device: $asked", asked.isEmpty())
    }

    @Test fun theLampsFollowPlayPauseAndStop() {
        val x = extras()
        app.aurora.touch.LightsKeep.change(graph) { it.copy(ha = true, haAddress = "http://192.168.1.20:8123", haHook = "film-night") }
        x.tick(); waitForAsks(1)
        fake.wants = false; x.tick(); waitForAsks(2)
        fake.wants = true; x.tick(); waitForAsks(3)
        x.close(); waitForAsks(4)
        assertEquals(listOf("play", "pause", "resume", "stop"), asked.map { Regex("\"event\":\"(\\w+)\"").find(it.second)!!.groupValues[1] })
        assertTrue("$asked", asked.all { it.first == "POST http://192.168.1.20:8123/api/webhook/film-night" })
        assertTrue("the title stays at home unless it is asked for: $asked", asked.all { "\"title\":\"\"" in it.second })
    }

    @Test fun theTitleGoesOnlyWhenAskedAndNeverIncognito() {
        val x = extras()
        app.aurora.touch.LightsKeep.change(graph) { it.copy(ha = true, haAddress = "http://192.168.1.20:8123", haHook = "film-night", sendTitle = true) }
        x.tick(); waitForAsks(1); assertTrue(asked.single().second, "Night Signal" in asked.single().second)
        incognito = true; fake.wants = false; x.tick(); waitForAsks(2); assertFalse(asked[1].second, "Night Signal" in asked[1].second)
    }

    @Test fun listeningPlaysOnWhenTheAppIsPutAway() {
        val x = extras()
        assertFalse("without listen mode leaving stops the film", x.staysOn())
        x.tools(3_000_000)!!.listen!!()
        assertTrue(x.listening); assertEquals(listOf(Listen.ON), said); assertEquals("the screen may sleep", listOf(false), keepOn)
        assertNull("the button goes while it is on", x.tools(3_000_000)!!.listen)
        assertNotNull("the service holds the app awake", shadowOf(RuntimeEnvironment.getApplication()).nextStartedService)
        assertTrue(x.staysOn()); x.tick(); assertTrue(x.listening); assertEquals(0, parked)
        x.seen(); x.leaveListen(); assertFalse(x.listening); assertEquals(listOf(false, true), keepOn)
    }

    @Test fun pausedAndPutAwayItEndsAsItAlwaysDid() {
        val x = extras(); x.tools(3_000_000)!!.listen!!()
        fake.wants = false
        assertFalse(x.staysOn()); assertFalse("listen mode ends with it", x.listening)
    }

    @Test fun pausedOutOfSightForTenMinutesTheStreamGoesBack() {
        val x = extras(); x.tools(3_000_000)!!.listen!!(); assertTrue(x.staysOn())
        fake.wants = false; x.tick(); assertTrue(x.listening)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(Listen.PAUSE_KEEPS_MS - 5_000)); x.tick(); assertTrue(x.listening); assertEquals(0, parked)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(10_000)); x.tick()
        assertFalse(x.listening); assertEquals(1, parked)
    }

    @Test fun theEndWithNothingToFollowStopsListening() {
        val x = extras(); x.tools(3_000_000)!!.listen!!(); assertTrue(x.staysOn())
        over = true; next = true; x.tick(); assertTrue("an episode that is followed plays on", x.listening); assertEquals(0, parked)
        next = false; x.tick(); assertFalse(x.listening); assertEquals(1, parked)
    }

    @Test fun theSleepTimerOutOfSightGivesTheStreamBackAtOnce() {
        val x = extras(); x.tools(3_000_000)!!.listen!!(); assertTrue(x.staysOn())
        x.tick(); assertTrue(x.listening)
        fake.wants = false; waits = true; x.tick()
        assertFalse(x.listening); assertEquals(1, parked)
    }

    @Test fun theLampsComeUpOnlyAtTheLastCredits() {
        val x = extras()
        app.aurora.touch.LightsKeep.change(graph) { it.copy(ha = true, haAddress = "http://192.168.1.20:8123", haHook = "film-night") }
        x.tick(); waitForAsks(1)
        credits = true; next = true; x.tick(); Thread.sleep(150); assertEquals("an episode is followed: the lamps stay down", 1, asked.size)
        next = false; x.tick(); waitForAsks(2)
        assertTrue(asked[1].second, "\"event\":\"credits\"" in asked[1].second)
    }

    @Test fun swipingTheNotificationAwayStopsTheSound() {
        val x = extras(); x.tools(3_000_000)!!.listen!!(); assertTrue(x.staysOn())
        x.dismissed()
        assertFalse(fake.wants); assertFalse(x.listening); assertEquals(1, parked)
    }

    @Test fun theLockScreenJumpsFifteenSecondsAndStaysInsideTheFilm() {
        val x = extras()
        x.jump(-15); x.jump(15); fake.at = 5_000; x.jump(-15); fake.at = 2_995_000; x.jump(15)
        assertEquals(listOf(585_000L, 600_000L, 0L, 3_000_000L), fake.seeks)
        x.playPause(); assertFalse(fake.wants); x.playPause(); assertTrue(fake.wants)
    }
}

/** The notification of listen mode, and the service that holds it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ListenServiceTest {
    private class Host(override var playing: Boolean = true) : ListenHost {
        override val title = "Night Signal"; override val line: String? = "S1:E1  ·  First Light"; override val art: android.graphics.Bitmap? = null
        override val token: android.media.session.MediaSession.Token? = null
        val jumps = ArrayList<Int>(); var toggled = 0; var gone = 0
        override fun jump(seconds: Int) { jumps += seconds }
        override fun playPause() { toggled++ }
        override fun dismissed() { gone++ }
    }

    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun theNotificationHasTitleAndFourButtons() {
        val n = ListenService.note(app, Host())
        assertEquals("Night Signal", n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
        assertEquals("S1:E1  ·  First Light", n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Back 15 seconds", "Pause", "Forward 15 seconds", "Stop listening"), n.actions.map { it.title.toString() })
        assertEquals(android.app.Notification.CATEGORY_TRANSPORT, n.category); assertEquals(android.app.Notification.VISIBILITY_PUBLIC, n.visibility)
        assertNotNull("a swipe is heard", n.deleteIntent)
        assertTrue("it stays while the sound plays", n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0)
        val paused = ListenService.note(app, Host(playing = false))
        assertEquals("Play", paused.actions[1].title.toString()); assertTrue("paused, it can be swiped away", paused.flags and android.app.Notification.FLAG_ONGOING_EVENT == 0)
    }

    @Test fun theServiceStandsInTheForegroundAndItsButtonsReachThePlayer() {
        val host = Host(); ListenService.start(app, host)
        val started = shadowOf(app).nextStartedService; assertEquals(ListenService::class.java.name, started.component!!.className)
        val c = Robolectric.buildService(ListenService::class.java, started).create().startCommand(0, 1)
        val service = c.get()
        assertNotNull(shadowOf(service).lastForegroundNotification); assertFalse(shadowOf(service).isStoppedBySelf)
        for (a in listOf("listen.back", "listen.forward", "listen.toggle")) service.onStartCommand(android.content.Intent(app, ListenService::class.java).setAction(a), 0, 2)
        assertEquals(listOf(-15, 15), host.jumps); assertEquals(1, host.toggled)
        // The swipe and the Stop button: the player is told, and the service goes.
        service.onStartCommand(android.content.Intent(app, ListenService::class.java).setAction("listen.gone"), 0, 3)
        assertEquals(1, host.gone); assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test fun withNoPlayerBehindItTheServiceLeavesAtOnce() {
        ListenService.stop(app)
        val service = Robolectric.buildService(ListenService::class.java).create().startCommand(0, 1).get()
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test fun swipedOutOfTheRecentAppsNothingPlaysOn() {
        val host = Host(); ListenService.start(app, host)
        val service = Robolectric.buildService(ListenService::class.java).create().startCommand(0, 1).get()
        service.onTaskRemoved(null)
        assertEquals(1, host.gone); assertTrue(shadowOf(service).isStoppedBySelf)
    }

    /**
     * What a headset, a car or the lock screen may ask of the film once it connects. The session asks its callback as
     * the library does: the older hook first, and the newer one when that hands back its placeholder.
     */
    @Test fun whoeverConnectsKeepsPlayAndPauseAndGainsTheTwoJumps() {
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(app).build()
        val session = androidx.media3.session.MediaSession.Builder(app, player).setId("listen-test").setCallback(ListenButtons.callback { }).build()
        try {
            val callback = ListenButtons.callback { }
            for (trusted in listOf(true, false)) {
                val who = androidx.media3.session.MediaSession.ControllerInfo.createTestOnlyControllerInfo("a.headset", 1, 10_001, 1, 1, trusted, android.os.Bundle.EMPTY, true)
                val first = callback.onConnect(session, who)
                val placeholder = first.isAccepted && first.sessionExtras?.getBoolean("androidx.media3.session.CALLBACK_NOT_IMPLEMENTED", false) == true
                val got = if (placeholder) callback.onConnectAsync(session, who).get() else first
                assertTrue("let in", got.isAccepted)
                val usual = androidx.media3.session.MediaSession.ConnectionResult.AcceptedResultBuilder(session, who).build()
                assertEquals("what the player may be asked, trusted $trusted", usual.availablePlayerCommands, got.availablePlayerCommands)
                val back = got.availableSessionCommands.contains(androidx.media3.session.SessionCommand("listen.back", android.os.Bundle.EMPTY))
                val forward = got.availableSessionCommands.contains(androidx.media3.session.SessionCommand("listen.forward", android.os.Bundle.EMPTY))
                if (trusted) {
                    assertTrue("play and pause", got.availablePlayerCommands.contains(Player.COMMAND_PLAY_PAUSE))
                    assertTrue("the two jumps", back && forward)
                } else assertFalse("an app Android does not trust gains nothing", back || forward)
            }
            // Someone turned away stays turned away.
            assertFalse(ListenButtons.letIn(androidx.media3.session.MediaSession.ConnectionResult.reject()).isAccepted)
        } finally { session.release(); player.release() }
    }

    @Test fun theManifestNamesTheServiceAsMediaPlayback() {
        val info = app.packageManager.getServiceInfo(android.content.ComponentName(app, ListenService::class.java), 0)
        assertFalse(info.exported); assertEquals(android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK, info.foregroundServiceType)
        val asked = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()
        assertTrue("$asked", "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" in asked)
    }
}
