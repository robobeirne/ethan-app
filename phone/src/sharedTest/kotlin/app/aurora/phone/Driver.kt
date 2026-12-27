package app.aurora.phone

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

/**
 * Drives the phone app on an emulator against tools/fake-silo/server.py, for the tests in this
 * folder. Each test runs in its own process with the app's data cleared (the test orchestrator),
 * so each starts at sign-in. [scenario] picks what the fake server does, as its doc string lists.
 *
 * Screenshots go to /data/local/tmp/walk/<name>/, kept by the shell user so CI can pull them.
 */
class Driver(private val name: String, scenario: String = "basic") {
    private val inst = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(inst)
    val server: String = InstrumentationRegistry.getArguments().getString("fakeSilo") ?: "http://10.0.2.2:8099"
    /**
     * The app under test: this process's own app, or another one (phone-e2e): the shrunk release
     * build when the releasePackage argument names it, else the debug build that appPackage names.
     */
    val pkg: String = InstrumentationRegistry.getArguments().let { it.getString("releasePackage") ?: it.getString("appPackage") }
        ?: inst.targetContext.packageName
    private val shots = "$SHOTS/" + (InstrumentationRegistry.getArguments().getString("shotsPrefix") ?: "") + name
    private var shot = 0

    init {
        // The aurora sky moves all the time, so the screen is never idle: look without waiting for it.
        Configurator.getInstance().waitForIdleTimeout = 0
        android.util.Log.i("Driver", "Driving $pkg")
        call("POST", "/api/v2/fake/reset", JSONObject().put("scenario", scenario).toString())
        device.executeShellCommand("mkdir -p $shots")
    }

    /** Starts the app from its launcher entry, on a fresh task. */
    fun launch() {
        val ctx = inst.targetContext
        settle()
        if (pkg == ctx.packageName) ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        // From another process: the launcher's own way in, through the shell.
        else device.executeShellCommand("monkey -p $pkg -c android.intent.category.LAUNCHER 1")
    }

    /** Signs in to the fake server; with [home] true, waits for Home. */
    fun signIn(address: String = server.removePrefix("http://"), user: String = "tester", password: String = "pw", home: Boolean = true) {
        find("Try the demo library")
        type("Server address", address)
        type("Username", user)
        type("Password", password)
        snap("sign-in")
        tap("Sign in")
        if (home) find("More info", 30_000)
    }

    /** From Home: the series page, then its first episode. */
    fun playFirstEpisode(label: String = "Play S1:E1") {
        tap("More info")
        find(label)
        snap("title")
        tap(label)
    }

    fun tap(text: String, ms: Long = 20_000) = press(ms) { find(text, it) }

    /** Taps what reads exactly [text]. */
    fun tapExact(text: String, ms: Long = 20_000) = press(ms) { findExact(text, it) }

    /**
     * Taps what [look] finds. The screen can redraw between the look and the tap: the found element is
     * then an old copy, and UI Automator refuses it before any touch is sent. So look again, never tap twice.
     */
    private fun press(ms: Long, look: (Long) -> UiObject2) {
        val until = System.currentTimeMillis() + ms
        while (true) {
            val left = until - System.currentTimeMillis()
            try { return look(left.coerceAtLeast(1_000)).click() } catch (e: StaleObjectException) { if (left <= 0) throw e }
        }
    }

    /** One tap on something that leaves by itself: gone before the tap is as good as tapped. */
    fun UiObject2.clickIfStill() { try { click() } catch (_: StaleObjectException) { } }

    /** Taps what reads exactly [text] if it is on screen now. */
    fun tapIfThere(text: String) {
        (device.findObject(By.text(text)) ?: device.findObject(By.desc(text)))?.clickIfStill()
    }

    /** Types into the field labelled [label]; the label's node is the fallback, as Compose reports fields late. */
    fun type(label: String, value: String) {
        val until = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < until) {
            if (dismissSystemDialog()) { Thread.sleep(500); continue }
            try {
                val field = device.findObjects(By.clazz("android.widget.EditText")).firstOrNull { f ->
                    f.text?.contains(label) == true || f.contentDescription?.contains(label) == true || f.hint?.contains(label) == true ||
                        f.findObject(By.textContains(label)) != null
                }
                if (field != null) { field.click(); field.text = value; settleKeyboard(); return }
            } catch (_: StaleObjectException) {
                // The screen redrew between the search and the read: look again.
            }
            Thread.sleep(250)
        }
        tap(label)
        Thread.sleep(300)
        val focused = device.findObject(By.focused(true))
        assertTrue("a field takes focus after a tap on \"$label\"", focused != null)
        focused!!.text = value
        settleKeyboard()
    }

    /** The keyboard slides in after a field takes focus and moves a dialog up with it: a tap found
     *  before the move lands outside the dialog and closes it. Wait for the screen to stop moving. */
    private fun settleKeyboard() {
        device.waitForIdle()
        Thread.sleep(800)
        device.waitForIdle()
    }

    /** The first element whose text or description holds [text], waiting up to [ms]. */
    fun find(text: String, ms: Long = 20_000): UiObject2 = findBy("\"$text\"", ms, ".*${Pattern.quote(text)}.*", By.descContains(text))

    /** The first element whose text or description is exactly [text]. */
    fun findExact(text: String, ms: Long = 20_000): UiObject2 = findBy("exactly \"$text\"", ms, Pattern.quote(text), By.desc(text))

    /**
     * One search of the screen asks for the words and for a system dialog together. Each search can take seconds
     * while the player opens, and a notice stands for seven: with a search per dialog first, one look fell in that time.
     */
    private fun findBy(what: String, ms: Long, words: String, byDesc: BySelector): UiObject2 {
        val asked = Pattern.compile(words, Pattern.DOTALL)
        val any = By.text(Pattern.compile("$words|${SYSTEM_WORDS.pattern}", Pattern.DOTALL))
        val until = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < until) {
            val hits = device.findObjects(any)
            try {
                // A system dialog on top hides the app from taps: clear it before looking.
                if (hits.any { SYSTEM_WORDS.matches(it.text.orEmpty()) } && dismissSystemDialog()) { Thread.sleep(500); continue }
                hits.firstOrNull { asked.matcher(it.text.orEmpty()).matches() }?.let { return it }
            } catch (_: StaleObjectException) {
                // The screen redrew between the search and the read: look again.
                continue
            }
            device.findObject(byDesc)?.let { return it }
            Thread.sleep(250)
        }
        val tree = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        snap("failed-" + what.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').lowercase())
        fail("$what did not show within ${ms / 1000} s. Screen:\n" + tree.lines().filter { "text=\"\"" !in it || "content-desc=\"\"" !in it }.joinToString("\n").take(6000))
        error("unreachable")
    }

    /** True when [text] is on screen now. */
    fun shows(text: String): Boolean = device.findObject(By.textContains(text)) != null || device.findObject(By.descContains(text)) != null

    /** Waits up to [ms] for [text] to leave the screen. */
    fun gone(text: String, ms: Long = 20_000) {
        val until = System.currentTimeMillis() + ms
        while (shows(text) && System.currentTimeMillis() < until) Thread.sleep(250)
        assertTrue("\"$text\" left the screen within ${ms / 1000} s", !shows(text))
    }

    /** A tap on the picture, clear of the play button in the middle and the bars: shows or hides the controls. */
    fun tapPicture() = device.click(device.displayWidth / 2, device.displayHeight / 4)

    /** On a phone held upright the film stands at the top: lays it across the screen. True when it did, and Back then stands it up again. */
    fun acrossTheScreen(): Boolean = shows("Close the player").let { shows("Full screen") }.also { if (it) { tapControl("Full screen", opens = "Fill screen"); Thread.sleep(1_500) } }

    /** Pauses the film and presses Home. A film that still plays goes on in a small window instead, with its stream open. */
    fun leavePaused() {
        device.pressKeyCode(android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)
        // A busy emulator took most of a second to pass the key on: Home came first, and the film went on in the small window.
        val until = System.currentTimeMillis() + 10_000
        while (!paused()) { assertTrue("the pause key pauses the film within 10 s", System.currentTimeMillis() < until); Thread.sleep(100) }
        device.pressHome()
    }

    /** What Android knows of the app's player, which is what its own media controls show. */
    private fun paused(): Boolean = device.executeShellCommand("dumpsys media_session").lines()
        .dropWhile { "package=$pkg" !in it }.firstOrNull { "state=PlaybackState" in it }.orEmpty().let { "PAUSED" in it || "state=2" in it }

    /**
     * Taps the player's button [name] until [opens] shows. While a film plays the controls hide 4 s after
     * the last touch, so a button on screen at one look can be gone at the next: a tap on the picture
     * brings it back, as a viewer does. On a phone held upright some buttons stand one tap behind More.
     * A button that does nothing still fails.
     */
    fun tapControl(name: String, opens: String, ms: Long = 20_000) {
        val until = System.currentTimeMillis() + ms
        while (!shows(opens) && System.currentTimeMillis() < until) {
            if (dismissSystemDialog()) { Thread.sleep(500); continue }
            val own = device.findObject(By.text(name)) ?: device.findObject(By.desc(name))
            val button = own ?: device.findObject(By.desc("More buttons"))
            // The button can leave between the look and the tap.
            if (button == null) tapPicture() else try { button.click() } catch (_: StaleObjectException) { continue }
            val wait = System.currentTimeMillis() + 2_000
            while (System.currentTimeMillis() < wait && !shows(opens) && (own != null || !shows(name))) Thread.sleep(100)
        }
        find(opens, 1_000)
    }

    /**
     * A freshly booted emulator often shows "Pixel Launcher isn't responding" over the app. That is
     * the emulator's own launcher, not this app (an app fault would name the app): close it.
     */
    fun dismissSystemDialog(): Boolean {
        // The first full-screen video brings Android's "Viewing full screen" notice, which hides the app from the test.
        device.findObject(By.text("Got it"))?.takeIf { device.findObject(By.textContains("full screen")) != null }?.let { it.clickIfStill(); return true }
        // The first film shows its touches once and waits for a tap.
        device.findObject(By.text("Got it"))?.takeIf { device.findObject(By.textContains("Your fingers on the picture")) != null }?.let { it.clickIfStill(); return true }
        if (device.findObject(By.textContains("isn't responding")) == null) return false
        if (device.findObject(By.textContains("$appLabel isn't responding")) != null) fail("The app stopped responding")
        // Close the stalled system app: Wait leaves it stalled, and its dialog comes back.
        (device.findObject(By.text("Close app")) ?: device.findObject(By.text("Wait")))?.clickIfStill()
        return true
    }

    /** Before the app starts: up to a minute for the emulator's own dialogs to clear and stay clear for 3 s. */
    fun settle() {
        val until = System.currentTimeMillis() + 60_000
        var clearSince = System.currentTimeMillis()
        while (System.currentTimeMillis() < until) {
            if (dismissSystemDialog()) clearSince = System.currentTimeMillis()
            else if (System.currentTimeMillis() - clearSince > 3_000) return
            Thread.sleep(500)
        }
    }

    private val appLabel by lazy { inst.targetContext.packageManager.let { pm -> pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() } }

    fun snap(step: String) {
        device.executeShellCommand("screencap -p $shots/%02d-%s.png".format(++shot, step))
    }

    /** What the fake server saw, as GET /api/v2/fake/state answers. */
    class State(val o: JSONObject) {
        private fun list(key: String): List<JSONObject> = o.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val starts: List<JSONObject> get() = list("starts")
        val startFiles: List<String> get() = starts.map { it.getString("file") }
        val stopped: List<String> get() = list("stops").map { it.getString("session") }
        val open: List<String> get() = starts.map { it.getString("session") }.filter { it !in stopped }
        val positions: List<JSONObject> get() = list("positions")
        /** Each time the player asked for a piece of a stream, by stream. */
        fun reads(session: String): Int = list("reads").count { it.optString("session") == session }
        val stopPositions: List<Double> get() = list("stops").map { it.optDouble("position", -1.0) }
        val progress: Int get() = o.getInt("progress")
        val refreshes: Int get() = o.getInt("refreshes")
        val logins: Int get() = o.getInt("logins")
        val refusedStarts: Int get() = o.getInt("refused_starts")
        private fun words(key: String): List<String> = o.getJSONArray(key).let { a: JSONArray -> (0 until a.length()).map { a.getString(it) } }
        /** Downloads: what was asked for, each transfer with its first byte, what arrived, what was deleted, and the places sent up. */
        val downloads: List<JSONObject> get() = list("downloads")
        val transfers: List<Long> get() = list("transfers").map { it.getLong("from") }
        val completed: List<String> get() = words("completed")
        val removed: List<String> get() = words("removed")
        val preparedAgain: Int get() = o.getInt("prepared_again")
        val synced: List<JSONObject> get() = list("synced")
        val pins: List<String> get() = o.getJSONArray("pins").let { a: JSONArray -> (0 until a.length()).map { a.getString(it) } }
        override fun toString() = o.toString()
    }

    fun state() = State(JSONObject(call("GET", "/api/v2/fake/state")))

    fun waitState(what: String, ms: Long = 15_000, ok: (State) -> Boolean): State {
        val until = System.currentTimeMillis() + ms
        var s = state()
        while (!ok(s) && System.currentTimeMillis() < until) { Thread.sleep(500); s = state() }
        assertTrue("$what. The server saw: $s", ok(s))
        return s
    }

    /**
     * The test's own line to the fake server, open. The emulator's network once let a first connection run into its five
     * seconds while the server stood idle, before the app was even started. Nothing has been sent at that point, so
     * opening it again changes nothing for either side. A request which was sent is never sent twice.
     */
    private fun connected(method: String, path: String): HttpURLConnection {
        var tries = 0
        while (true) {
            val c = URL(server + path).openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 5_000; c.readTimeout = 5_000
            if (method == "POST") { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json") }
            try { c.connect(); return c } catch (e: java.io.IOException) {
                c.disconnect()
                if (++tries == 3) throw e
                android.util.Log.w("Driver", "No connection to the fake server, try $tries: $e")
            }
        }
    }

    private fun call(method: String, path: String, body: String? = null): String {
        val c = connected(method, path)
        if (method == "POST") {
            c.outputStream.use { o -> body?.let { o.write(it.toByteArray()) } }
        }
        return try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    companion object {
        /** Kept by the shell user, so the screenshots outlive the test app; CI pulls them. */
        const val SHOTS = "/data/local/tmp/walk"
        /** What [dismissSystemDialog] looks for. */
        private val SYSTEM_WORDS = Regex("Got it|.*isn't responding.*", RegexOption.DOT_MATCHES_ALL)
    }
}
