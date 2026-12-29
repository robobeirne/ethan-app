package app.aurora.tv

import androidx.compose.runtime.CompositionLocalProvider
import app.aurora.silo.Account
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.ServerCheck
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Signing in again, for a sign-in that ran out and for a PIN nobody remembers: with a code, on the phone or by hand. */
class UseSignInTest : UseBase() {
    private val server = MockWebServer()
    private var who = "7"
    private var approved = true
    /** How long the server takes over every code after the first. */
    private var slow = 0L
    private var asked = 0
    private val url get() = server.url("/").toString().trimEnd('/')

    @Before fun serve() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/api/v2/auth/device/start" -> { if (asked++ > 0) Thread.sleep(slow); json("""{"device_code":"dc","user_code":"48217730","verification_uri":"https://silo.example.com/activate","verification_uri_complete":"https://silo.example.com/activate?code=48217730","expires_in":900,"interval":2}""", 201) }
                "/api/v2/auth/device/poll" -> if (!approved) json("""{"status":"pending","opened":false,"poll_after":2}""") else json("""{"status":"approved","opened":true,"poll_after":2,"profile_id":"","profile_token":"","tokens":{"access_token":"new","refresh_token":"new-r","user":{"id":"$who","username":"alex"}}}""")
                else -> json("""{"title":"Not found","status":404}""", 404)
            }
        }
        server.start()
    }
    @After fun stop() = server.close()
    private fun json(body: String, code: Int = 200) = MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private fun signedIn() {
        val me = graph.store.profile
        graph.enterDemo(false)
        graph.store.server = url; graph.store.accessToken = "old"; graph.store.refreshToken = "old-r"
        graph.store.account = Account(id = "7", username = "alex"); graph.store.profile = me; graph.store.profileToken = "door"
    }
    private var opened = 0
    private fun check() = rule.setContent { CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) { ServerCheck(onCancel = {}) { opened++ } } }

    @Test fun aSignInThatRanOutSaysSo() {
        graph.enterDemo(false); approved = false
        rule.setContent { AuroraRoot(graph, Route.SignIn(url, "Silo", expired = true)) }; settle(1500)
        snap("use-expired")
        assertTrue("${all()}", has("Your sign-in has expired"))
        assertTrue("and what to do", has("Sign in again to carry on."))
    }

    @Test fun aCodeClearsThePinAndNobodyIsSignedOut() {
        signedIn(); check(); settle(1200)
        snap("use-pin-code")
        assertTrue("the code: ${all()}", has("4821 7730"))
        assertTrue(has("Use a password instead"))
        settle(3000)
        assertEquals("approved, it opens once", 1, opened)
        assertEquals("the profile stays", "p1", graph.store.profile?.id)
        assertEquals("with its own door", "door", graph.store.profileToken)
    }

    @Test fun anotherAccountOpensNothing() {
        who = "9"; signedIn(); check(); settle(4200)
        assertEquals(0, opened)
        assertTrue("${all()}", has("That is another account"))
        assertEquals("this TV stays signed in as it was", "old", graph.store.accessToken)
        assertEquals("p1", graph.store.profile?.id)
        assertFalse(graph.store.account?.id == "9")
    }

    /** The next code takes a while to come: why the last one opened nothing stands there meanwhile. */
    @Test fun theReasonStaysWhileTheNextCodeIsOnItsWay() {
        who = "9"; slow = 3000; signedIn(); check()
        repeat(40) { if (asked < 2) settle(300) }; settle(300)
        snap("use-pin-again")
        assertTrue("${all()}", has("Asking for a code"))
        assertTrue("${all()}", has("That is another account"))
    }

    @Test fun thePasswordGoesOnThePhoneToo() {
        signedIn(); who = "9"; check(); settle(1200)
        click("Use a password instead")
        assertTrue("${all()}", has("Type on your phone"))
        click("Type on your phone", 1500)
        snap("use-pin-phone")
        assertTrue("${all()}", has("Use the TV’s keyboard"))
    }
}
