package app.aurora.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.UpdatePanel
import app.aurora.tv.ui.theme.G
import app.aurora.tv.update.Release
import app.aurora.tv.update.ReleaseAsset
import app.aurora.tv.update.UpdateCheck
import app.aurora.tv.update.Updater
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import okio.source
import org.junit.Assert.assertFalse
import org.junit.Test
import org.robolectric.Shadows

/** Long notes never push what went wrong, or the way on, off the update page. */
class UpdatePageTest : UseBase() {
    private val refused = "The download doesn't match its published checksum. Not installed."

    private fun open(lines: Int, slow: Boolean = false) {
        Shadows.shadowOf(rule.activity.packageManager).setCanRequestPackageInstalls(true)
        val http = OkHttpClient.Builder().addInterceptor { c ->
            val sum = c.request().url.encodedPath.endsWith(".sha256")
            Response.Builder().request(c.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(if (slow && !sum) Slow().source().buffer().asResponseBody() else (if (sum) "0".repeat(64) else "not an app").toResponseBody()).build()
        }.build()
        val apk = ReleaseAsset("aurora.apk", "https://example.invalid/aurora.apk", if (slow) 1_000 else 10)
        val notes = "# 9.9.9\n\nThree faults fixed that people met in daily use.\n\n## Fire TV\n\n" + (1..lines).joinToString("\n") { "- Point $it is that you switch profile and land on that profile's Home. Before, the app stayed on the old profile's page." }
        val offer = UpdateCheck.Available(Release("v9.9.9", body = notes, assets = listOf(apk, ReleaseAsset("aurora.apk.sha256", "https://example.invalid/aurora.apk.sha256"))), apk)
        val updater = Updater(rule.activity, http, "0.1.0")
        rule.setContent {
            val input = LocalInputModeManager.current
            LaunchedEffect(Unit) { input.requestInputMode(InputMode.Keyboard) }
            CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
                Box(Modifier.fillMaxSize().background(G.ground)) { UpdatePanel(offer, updater = updater) {} }
            }
        }
        settle(1200)
    }

    /** A file that comes in one byte at a time and does not end within a test. */
    private class Slow : java.io.InputStream() {
        override fun read(): Int { Thread.sleep(50); return 1 }
        override fun read(b: ByteArray, off: Int, len: Int): Int { b[off] = read().toByte(); return 1 }
    }

    private fun whole(text: String) {
        val node = rule.onNodeWithText(text, substring = true)
        node.assertIsDisplayed()
        val got = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(got) }
        assertFalse("cut: $text", got.first().hasVisualOverflow)
    }

    @Test fun aRefusalShowsInFullUnderLongNotes() {
        open(12); snap("update-long")
        keys(listOf(Key.Enter), 1500)
        snap("update-refused")
        whole(refused); rule.onNodeWithText("Download and install", substring = true).assertIsDisplayed(); rule.onNodeWithText("Not now").assertIsDisplayed(); whole("Point 1 "); whole("Downloader app")
    }

    @Test fun aDownloadUnderWayHasAButtonToo() {
        open(12, slow = true)
        // A quick hand presses OK twice: the second one stops nothing.
        rule.onRoot().performKeyInput { pressKey(Key.Enter); pressKey(Key.Enter) }
        settle(2500)
        snap("update-running"); rule.onNodeWithText("Stop the download").assertIsDisplayed().assertIsFocused()
        keys(listOf(Key.Enter), 1200)
        rule.onNodeWithText("Download and install", substring = true).assertIsDisplayed().assertIsFocused()
        // And the next try starts afresh.
        keys(listOf(Key.Enter), 2500)
        rule.onNodeWithText("Stop the download").assertIsDisplayed()
    }

    @Test fun shortNotesShowAll() {
        open(3)
        snap("update-three"); (1..3).forEach { whole("Point $it ") }; rule.onNodeWithText("Not now").assertIsDisplayed()
    }
}
