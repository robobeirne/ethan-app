package app.aurora.phone

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * The phone app on an emulator against tools/fake-silo/server.py: sign in, open the series, play
 * the first episode and act on its marks, then let Next Up carry on to the second. The fake server
 * keeps what the app reported, so the test also checks that every stream opened is closed again:
 * a Silo account counts streams, and one left open blocks the next device.
 *
 * Runs only where a fake server answers, on CI's emulator job:
 *   ./gradlew :phone:connected<Brand>DebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.fakeSilo=http://10.0.2.2:8099
 */
@RunWith(AndroidJUnit4::class)
class PlayerOnFakeServerTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(inst)
    private val server = InstrumentationRegistry.getArguments().getString("fakeSilo") ?: "http://10.0.2.2:8099"
    private var shots = 0

    @Before fun fresh() {
        // The aurora sky moves all the time, so the screen is never idle: look without waiting for it.
        Configurator.getInstance().waitForIdleTimeout = 0
        call("POST", "/api/v2/fake/reset")
        device.executeShellCommand("mkdir -p $SHOTS")
    }

    @Test fun twoEpisodesWithSkipsUndoAndNextUp() {
        val ctx = inst.targetContext
        settle()
        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))

        // Sign in: the server, then any name and password.
        find("Try the demo library")
        snap("sign-in-empty")
        type("Server address", server.removePrefix("http://"))
        type("Username", "tester")
        type("Password", "pw")
        snap("sign-in")
        find("Sign in").click()

        // Home opens on the one series; its page offers the first episode.
        find("More info", 30_000)
        snap("home")
        find("More info").click()
        find("Play S1:E1")
        snap("title")
        find("Play S1:E1").click()

        // 2 to 8 s is a recap the profile skips itself: the pill says so and offers it back.
        find("Recap skipped", 45_000)
        snap("recap-skipped")
        find("Watch the recap").click()
        // Given back once, the recap plays and offers a Skip button instead.
        find("Skip Recap", 15_000)
        snap("skip-recap")
        find("Skip Recap").click()
        // 10 to 25 s is the intro: a button, never a skip by itself.
        find("Skip Intro", 20_000)
        snap("skip-intro")
        find("Skip Intro").click()

        // The credits from 45 s open Next Up with its countdown.
        find("Next episode in", 45_000)
        find("Second Wind")
        snap("next-up")
        find("Play next episode").click()

        // The second episode plays from its start (its own recap is skipped again) and the first stream is closed.
        find("Recap skipped", 45_000)
        snap("second-episode")
        waitState("the first episode's stream closed and the second opened") { s ->
            s.starts.map { it.second } == listOf("f1", "f2") && s.stops.any { it == s.starts[0].first }
        }

        // Back leaves the player, and the second stream is closed too.
        device.pressBack()
        find("First Light", 20_000)
        snap("back-on-title")
        val end = waitState("both streams closed") { s -> s.starts.all { st -> st.first in s.stops } }
        assertTrue("progress reported while playing", end.progress >= 1)
    }

    // ---------- helpers ----------

    /**
     * Types into the field labelled [label]. Compose reports its fields as EditText once the
     * accessibility tree has settled, so the label's node is the fallback: a tap focuses the field
     * under it, and the focused node takes the text.
     */
    private fun type(label: String, value: String) {
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until) {
            if (dismissSystemDialog()) { Thread.sleep(500); continue }
            try {
                val field = device.findObjects(By.clazz("android.widget.EditText")).firstOrNull { f ->
                    f.text?.contains(label) == true || f.contentDescription?.contains(label) == true || f.hint?.contains(label) == true ||
                        f.findObject(By.textContains(label)) != null
                }
                if (field != null) { field.click(); field.text = value; return }
            } catch (_: StaleObjectException) {
                // The screen redrew between the search and the read: look again.
            }
            Thread.sleep(250)
        }
        find(label).click()
        Thread.sleep(300)
        val focused = device.findObject(By.focused(true))
        assertTrue("a field takes focus after a tap on \"$label\"", focused != null)
        focused!!.text = value
    }

    /** The first element whose text or description holds [text], waiting up to [ms]. */
    private fun find(text: String, ms: Long = 20_000): UiObject2 {
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            // A system dialog on top hides the app from taps: clear it before looking.
            if (dismissSystemDialog()) { Thread.sleep(500); continue }
            (device.findObject(By.textContains(text)) ?: device.findObject(By.descContains(text)))?.let { return it }
            Thread.sleep(250)
        }
        val tree = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        snap("failed-" + text.replace(Regex("[^A-Za-z0-9]+"), "-").lowercase())
        fail("\"$text\" did not show within ${ms / 1000} s. Screen:\n" + tree.lines().filter { "text=\"\"" !in it || "content-desc=\"\"" !in it }.joinToString("\n").take(6000))
        error("unreachable")
    }

    /**
     * A freshly booted emulator often shows "Pixel Launcher isn't responding" over the app. That is
     * the emulator's own launcher, not this app (an app fault would name the app): answer Wait.
     */
    private fun dismissSystemDialog(): Boolean {
        if (device.findObject(By.textContains("isn't responding")) == null) return false
        if (device.findObject(By.textContains("$appLabel isn't responding")) != null) fail("The app stopped responding")
        // Close the stalled system app: Wait leaves it stalled, and its dialog comes back.
        (device.findObject(By.text("Close app")) ?: device.findObject(By.text("Wait")))?.click()
        return true
    }

    /** Before the app starts: up to a minute for the emulator's own dialogs to clear and stay clear for 3 s. */
    private fun settle() {
        val until = System.currentTimeMillis() + 60_000
        var clearSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < until) {
            if (dismissSystemDialog()) clearSince = System.currentTimeMillis()
            else if (System.currentTimeMillis() - clearSince > 3_000) return
            Thread.sleep(500)
        }
    }

    private val appLabel by lazy { inst.targetContext.applicationInfo.loadLabel(inst.targetContext.packageManager).toString() }

    private fun snap(name: String) {
        device.executeShellCommand("screencap -p $SHOTS/%02d-%s.png".format(++shots, name))
        // What the test sees at this step, in the test's logcat, for a failure read later on CI.
        val tree = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        tree.chunked(3_000).forEach { android.util.Log.i("PlayerWalk", "$name: $it") }
    }

    private class State(val starts: List<Pair<String, String>>, val stops: List<String>, val progress: Int)

    private fun state(): State {
        val o = JSONObject(call("GET", "/api/v2/fake/state"))
        val starts = o.getJSONArray("starts").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { s -> s.getString("session") to s.getString("file") } } }
        val stops = o.getJSONArray("stops").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("session") } }
        return State(starts, stops, o.getInt("progress"))
    }

    private fun waitState(what: String, ms: Long = 15_000, ok: (State) -> Boolean): State {
        val until = System.currentTimeMillis() + ms
        var s = state()
        while (!ok(s) && System.currentTimeMillis() < until) { Thread.sleep(500); s = state() }
        assertTrue("$what: started ${s.starts}, stopped ${s.stops}", ok(s))
        return s
    }

    private fun call(method: String, path: String): String {
        val c = URL(server + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 5_000; c.readTimeout = 5_000
        if (method == "POST") { c.doOutput = true; c.outputStream.close() }
        return try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    companion object {
        /** Kept by the shell user, so the screenshots outlive the test app; CI pulls them. */
        const val SHOTS = "/data/local/tmp/walk"
    }
}
