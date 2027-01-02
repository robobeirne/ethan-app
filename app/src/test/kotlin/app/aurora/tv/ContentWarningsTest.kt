package app.aurora.tv

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import app.aurora.silo.Catalog
import app.aurora.silo.DemoCatalog
import app.aurora.silo.ScoreShelf
import app.aurora.silo.SiloRequest
import app.aurora.silo.SiloResponse
import app.aurora.silo.SiloTransport
import app.aurora.silo.titles.Concern
import app.aurora.silo.titles.TitleData
import app.aurora.tv.ui.nav.Lift
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.SRow
import app.aurora.tv.ui.screens.SettingsPages
import app.aurora.tv.ui.screens.WarningsKeyPage
import app.aurora.tv.ui.screens.titleDataRows
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 0.58: content warnings from Does the Dog Die, with the viewer's own key, for the topics they ticked. */
class ContentWarningsTest : UseBase() {
    private class Numbered(private val inner: Catalog) : Catalog by inner {
        override suspend fun item(id: String) = inner.item(id).copy(imdbId = "tt0050798")
    }
    private val secret = "ddd_my-own-secret"
    private val asked = mutableListOf<SiloRequest>()
    private var code = 200
    private val found = """[{"id":10752,"name":"Anything","releaseYear":1957,"itemTypeId":15,"itemTypeName":"Movie","imdbId":"tt0050798"}]"""
    private val detail = """{"id":10752,"imdbId":"tt0050798","topicItemStats":[
        {"yesSum":57,"noSum":3,"topicName":"a dog dies"},{"yesSum":1,"noSum":40,"topicName":"there are jump scares"},
        {"yesSum":12,"noSum":2,"topicName":"there are flashing lights or images"},{"yesSum":30,"noSum":2,"topicName":"there are clowns"},{"yesSum":9,"noSum":1,"topicName":"there is copaganda"}]}"""

    @Before fun link() {
        graph.standIn = Numbered(DemoCatalog(0))
        graph.dataBook.asks = true; graph.dataBook.barcode = false
        graph.dataBook.data = TitleData(object : SiloTransport {
            override suspend fun send(request: SiloRequest): SiloResponse {
                asked += request
                return object : SiloResponse {
                    override val code = this@ContentWarningsTest.code
                    override fun header(name: String): String? = if (name == "X-RateLimit-Limit-Month") "5000" else if (name == "X-RateLimit-Remaining-Month") "4321" else null
                    override fun string() = if (this@ContentWarningsTest.code != 200) """{"error":"invalid_api_key"}""" else if ("/items/10752" in request.url) detail else if ("/itemtypes" in request.url) "[]" else found
                    override fun read(buffer: ByteArray) = -1
                    override fun close() {}
                }
            }
        }, { ScoreShelf.Memory() }, "test")
    }
    @After fun unlink() { graph.standIn = null; graph.dataBook.dogKey = ""; graph.settings.kidsMode = "auto"; graph.kidsChanged() }

    private fun upToWarnings() { var n = 0; while (!focusedLabel().startsWith("Warnings") && n++ < 3) keys(listOf(Key.DirectionUp), 400) }

    @Test fun aTitlePageFoldsItsWarningsAndOpensThemOnOk() {
        graph.dataBook.dogKey = secret
        show(Route.Details("m1")); settle(1500); snap("058-warnings-folded")
        assertTrue("${all()}", has("Warnings: 2"))
        assertFalse("nothing is given away before it is asked for", has("a dog dies"))
        assertTrue("the site is named where its answers show", has("Powered by DoesTheDogDie.com"))
        assertTrue("OK still plays: ${focusedLabel()}", focusedLabel().contains("Play") || focusedLabel().contains("Resume"))
        upToWarnings()
        assertTrue("Up from the buttons: ${focusedLabel()}", focusedLabel().startsWith("Warnings: 2"))
        snap("058-warnings-focused")
        keys(listOf(Key.Enter), 800); snap("058-warnings-open")
        assertTrue("${all()}", has("Warnings: a dog dies, flashing lights or images"))
        assertFalse("clowns are not one of this profile's topics", has("clowns"))
        keys(listOf(Key.Enter), 1200); snap("058-warnings-votes")
        assertTrue("${all()}", has("57 of 60 say yes")); assertTrue(has("12 of 14 say yes")); assertTrue("and what does not happen", has("1 of 41 say yes"))
        assertEquals("Close", focusedLabel())
        back(1000)
        assertTrue("Back closes the votes and the line has the focus again: ${focusedLabel()}", focusedLabel().startsWith("Warnings:"))
        assertFalse(has("57 of 60 say yes"))
        keys(listOf(Key.DirectionDown), 500)
        assertTrue("Down is the buttons: ${focusedLabel()}", focusedLabel().contains("Play") || focusedLabel().contains("Resume"))
    }

    @Test fun theKeyTravelsInItsHeaderOnly() {
        graph.dataBook.dogKey = secret
        show(Route.Details("m1")); settle(1500)
        assertEquals(listOf("https://www.doesthedogdie.com/api/v3/items?imdb=tt0050798", "https://www.doesthedogdie.com/api/v3/items/10752"), asked.map { it.url })
        assertTrue(asked.all { r -> r.headers.any { it.first == "X-API-KEY" && it.second == secret } })
        assertFalse("nowhere on the page", all().any { secret in it })
        assertFalse("nor in the log", org.robolectric.shadows.ShadowLog.getLogs().any { secret in (it.msg ?: "") })
    }

    @Test fun anAnswerIsKeptSoThePageOpenedAgainAsksNobody() {
        graph.dataBook.dogKey = secret
        kotlinx.coroutines.runBlocking { graph.dataBook.data.warningsOf(graph.catalog.item("m1"), secret, false) }
        assertEquals(2, asked.size)
        show(Route.Details("m1")); settle(1200)
        assertTrue(has("Warnings: 2")); assertEquals(2, asked.size)
    }

    @Test fun withoutAKeyNothingIsAskedAndThePageIsAsItWas() {
        show(Route.Details("m1")); settle(1200)
        assertTrue(asked.isEmpty()); assertFalse(has("Warnings"))
    }

    @Test fun aChildsPageAsksNothing() {
        graph.dataBook.dogKey = secret
        graph.settings.kidsMode = "on"; graph.kidsChanged()
        show(Route.Details("m1")); settle(1200)
        assertTrue(asked.isEmpty()); assertFalse(has("Warnings"))
    }

    @Test fun theLineKeepsItsPlaceWhileTheAnswerIsOnItsWay() {
        graph.dataBook.dogKey = secret
        Lift.landing = null
        rule.mainClock.autoAdvance = false
        rule.setContent { AuroraRoot(graph, Route.Details("m1")) }
        val tops = HashSet<Int>()
        repeat(50) { Thread.sleep(30); rule.mainClock.advanceTimeBy(50); rule.waitForIdle(); Lift.landing?.let { tops += (it.top / 2).toInt() } }
        rule.mainClock.autoAdvance = true
        assertTrue(has("Warnings: 2"))
        assertEquals("one place for the title: $tops", 1, tops.size)
    }

    @Test fun aTitleTheSiteDoesNotListSaysSo() {
        graph.dataBook.dogKey = secret; code = 404
        show(Route.Details("m1")); settle(1200)
        assertTrue("${all()}", has("Warnings: not listed"))
    }

    @Test fun theDemoLibraryInventsItsWarningsAndAsksNobody() {
        graph.dataBook.asks = false; graph.dataBook.dogKey = secret
        show(Route.Details("m1")); settle(1200)
        assertTrue("${all()}", has("Warnings:")); assertTrue(asked.isEmpty())
    }

    @Test fun theSettingsPageHoldsTheKeyTheTestAndTheTopics() {
        show(Route.SettingsPage("warnings")); settle(1000); snap("058-warnings-settings")
        assertTrue(has("Does the Dog Die key")); assertTrue(has("Not set")); assertTrue(has("Warn me about")); assertTrue(has("An animal dies"))
        assertFalse("no test without a key", has("Test the key"))
        keys(listOf(Key.Enter), 1200); snap("058-warnings-key")
        assertTrue("${all()}", has("Type it here")); assertTrue(has("doesthedogdie.com"))
    }

    @Test fun aKeyThatIsSetCanBeTestedAndIsNeverShown() {
        graph.dataBook.dogKey = secret
        show(Route.SettingsPage("warnings")); settle(1000)
        assertTrue(has("Test the key")); assertFalse("the key itself is never shown", all().any { secret in it })
        keys(listOf(Key.DirectionDown, Key.Enter), 1200); snap("058-warnings-tested")
        assertEquals("https://www.doesthedogdie.com/api/v3/itemtypes", asked.last().url)
        assertTrue("${all()}", has("Works")); assertTrue(has("4321 of 5000"))
    }

    @Test fun aTopicIsSwitchedOffForThisProfile() {
        val rows = titleDataRows("warnings", graph)
        val dogs = rows.filterIsInstance<SRow.Pick>().first { it.title == "An animal dies" }
        assertEquals("on", dogs.choice.current)
        dogs.choice.set("off")
        assertFalse(Concern.AnimalDeath in graph.dataBook.concerns); assertTrue(Concern.JumpScares in graph.dataBook.concerns)
        assertEquals("every topic has its switch", Concern.entries.size, rows.filterIsInstance<SRow.Pick>().size)
        graph.dataBook.concerns = Concern.starters
    }

    @Test fun theKeyIsTypedTriedAndKept() {
        var closed = 0
        rule.setContent { CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
            val mode = androidx.compose.ui.platform.LocalInputModeManager.current
            androidx.compose.runtime.LaunchedEffect(Unit) { mode.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
            WarningsKeyPage { closed++ }
        } }; settle(1000)
        assertEquals("Type it here", focusedLabel())
        keys(listOf(Key.DirectionCenter), 800)
        assertTrue("the keyboard has the focus: ${focusedLabel()}", focusedLabel().equals("a", true)); snap("058-warnings-typing")
        code = 401
        keys(listOf(Key.DirectionCenter), 300); save()
        assertTrue("a refused key says so: ${all()}", has("does not know this key")); assertEquals("", graph.dataBook.dogKey)
        code = 200; save()
        assertEquals("a", graph.dataBook.dogKey); assertEquals(1, closed)
    }
    private fun save() {
        rule.onAllNodes(hasContentDescription("Save") or hasText("Save")).onFirst().fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke(); settle(800)
    }

    @Test fun findASettingKnowsThePageByTheWordsPeopleUse() {
        val door = SRow.Door(SettingsPages.byId.getValue("warnings")) {}
        for (w in listOf("warnings", "content", "trigger", "dog", "needles")) assertTrue(w, SettingsPages.match(door, w) >= 3)
        show(Route.SettingsPage("looks")); settle(1000)
        var n = 0; while (!has("Content warnings") && n++ < 30) keys(listOf(Key.DirectionDown), 100)
        assertTrue("the Look group has the door: ${all()}", has("Content warnings"))
        snap("058-warnings-door")
    }
}
