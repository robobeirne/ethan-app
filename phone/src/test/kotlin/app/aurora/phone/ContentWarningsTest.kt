package app.aurora.phone

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import app.aurora.silo.titles.Concern
import app.aurora.touch.DataPrefs
import app.aurora.touch.TouchApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 0.58: content warnings from Does the Dog Die on a title page, and the page in Settings where the viewer's own key goes in. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ContentWarningsBase(device: String) {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val kit by lazy { TitleDataKit(rule, this, device, "warnings") }
    private val secret = "ddd_my-own-secret"
    private val found = """[{"id":10752,"name":"Anything","releaseYear":1957,"itemTypeId":15,"itemTypeName":"Movie","imdbId":"tt0050798"}]"""
    private val detail = """{"id":10752,"imdbId":"tt0050798","topicItemStats":[
        {"yesSum":57,"noSum":3,"topicName":"a dog dies"},{"yesSum":1,"noSum":40,"topicName":"there are jump scares"},
        {"yesSum":12,"noSum":2,"topicName":"there are flashing lights or images"},{"yesSum":30,"noSum":2,"topicName":"there are clowns"},{"yesSum":9,"noSum":1,"topicName":"there is copaganda"}]}"""

    @Before fun fresh() {
        kit.before()
        kit.numbers = { it.copy(imdbId = "tt0050798") }
        kit.answer = { url -> if ("/items/10752" in url) detail else if ("/itemtypes" in url) "[]" else found }
        kit.headers = mapOf("X-RateLimit-Limit-Month" to "5000", "X-RateLimit-Remaining-Month" to "4321")
    }
    @After fun away() = kit.after()
    private fun start() = rule.setContent { TouchApp(kit.env) }

    @Test fun aFilmsWarningsStayFoldedUntilTheyAreAskedFor() {
        kit.kept["prefs.dogKey"] = secret
        start(); kit.openFilm()
        kit.waitFor("Warnings: 2"); kit.reach("Warnings: 2"); kit.snap("folded")
        assertFalse("nothing is given away before it is asked for", kit.shows("a dog dies"))
        assertTrue("the site is named where its answers show", kit.shows("Powered by DoesTheDogDie.com"))
        kit.tap("Warnings: 2"); kit.waitFor("Warnings: a dog dies, flashing lights or images"); kit.snap("open")
        assertFalse("clowns are not one of this profile's topics", kit.shows("clowns"))
        kit.tap("Warnings: a dog dies"); kit.waitFor("57 of 60 say yes"); kit.snap("votes")
        assertTrue(kit.shows("12 of 14 say yes")); assertTrue("and what does not happen", kit.shows("1 of 41 say yes"))
        assertEquals(listOf("https://www.doesthedogdie.com/api/v3/items?imdb=tt0050798", "https://www.doesthedogdie.com/api/v3/items/10752"), kit.asked.map { it.url })
        assertTrue("the key goes in its header", kit.asked.all { r -> r.headers.any { it.first == "X-API-KEY" && it.second == secret } })
        assertFalse("and is nowhere on the page", kit.shows(secret))
    }

    @Test fun withoutAKeyNothingIsAskedAndThePageIsAsItWas() {
        start(); kit.openFilm()
        assertTrue(kit.asked.isEmpty()); assertFalse(kit.shows("Warnings"))
    }

    @Test fun aTitleTheSiteDoesNotListSaysSo() {
        kit.kept["prefs.dogKey"] = secret; kit.code = 404
        start(); kit.openFilm()
        kit.waitFor("Warnings: not listed")
    }

    @Test fun theDemoLibraryInventsItsWarningsAndAsksNobody() {
        DataPrefs.asksInDemo = false; kit.kept["prefs.dogKey"] = secret
        start(); kit.openFilm()
        kit.waitFor("Warnings:"); assertTrue(kit.asked.isEmpty())
    }

    @Test fun theKeyIsTriedBeforeItIsKeptAndTestedAfter() {
        start(); kit.openPage("Content warnings", "Does the Dog Die key"); kit.snap("settings")
        assertTrue(kit.shows("Not set")); assertTrue(kit.shows("Warn me about")); assertFalse("no test without a key", kit.shows("Test the key"))
        kit.tap("Does the Dog Die key"); kit.waitFor("Paste the key here"); kit.snap("key")
        kit.code = 401
        kit.type("abc"); kit.tap("Save"); kit.waitFor("does not know this key")
        assertNull("a refused key is not kept", kit.kept["prefs.dogKey"])
        kit.code = 200; kit.tap("Save"); rule.waitUntil(5_000) { rule.waitForIdle(); kit.kept["prefs.dogKey"] == "abc" }
        kit.waitFor("Test the key"); kit.tap("Test the key")
        rule.waitUntil(5_000) { rule.waitForIdle(); DataPrefs.keySaid == "Works" }
        kit.snap("tested")
        assertTrue(kit.asked.all { it.url == "https://www.doesthedogdie.com/api/v3/itemtypes" })
        assertFalse("the key itself is never shown", kit.shows("abc"))
    }

    @Test fun aTopicIsSwitchedOffForThisProfile() {
        start(); kit.openPage("Content warnings", "Warn me about")
        val topic = Concern.starters.first()
        assertTrue(topic in DataPrefs.concerns(kit.env))
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(topic.label)); rule.waitForIdle()
        kit.tap(topic.label)
        rule.waitUntil(5_000) { rule.waitForIdle(); topic !in DataPrefs.concerns(kit.env) }
        assertEquals("the others stay", Concern.starters - topic, DataPrefs.concerns(kit.env))
        kit.snap("topics")
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi", sdk = [34])
class PhoneContentWarningsTest : ContentWarningsBase("phone")

@Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
class TabletContentWarningsTest : ContentWarningsBase("tablet")
