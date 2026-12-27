package app.aurora.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import app.aurora.tv.ui.nav.LocalNav
import app.aurora.tv.ui.nav.Navigator
import app.aurora.tv.ui.nav.Route
import app.aurora.tv.ui.screens.UpdatePanel
import app.aurora.tv.update.Release
import app.aurora.tv.update.ReleaseAsset
import app.aurora.tv.update.UpdateCheck
import app.aurora.tv.update.Updater
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.buffer
import okio.source
import java.io.File
import java.security.MessageDigest

/**
 * Debug builds only. The real update page, download, checks and install, with files/probe.apk as the
 * release: this stands in for GitHub alone, so nothing the page does is left out.
 */
class UpdateProbe : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as AuroraApp).graph
        val apk = File(filesDir, "probe.apk")
        val github = OkHttpClient.Builder().addInterceptor { chain ->
            val type = "application/octet-stream".toMediaType()
            val body = if (chain.request().url.encodedPath.endsWith(".sha256")) Updater.hex(MessageDigest.getInstance("SHA-256").digest(apk.readBytes())).toResponseBody(type)
            else apk.source().buffer().asResponseBody(type, apk.length())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body).build()
        }.build()
        val file = ReleaseAsset("test.apk", "https://example.invalid/test.apk", apk.length())
        val notes = "# 99.0.0\n\nA test update with long notes.\n\n## Fire TV\n\n" + (1..9).joinToString("\n") { "- Line $it of the notes, long enough to take two whole lines of the page as real notes do on a television." }
        val offer = UpdateCheck.Available(Release("v99.0.0", body = notes, assets = listOf(file, ReleaseAsset("test.apk.sha256", "https://example.invalid/test.apk.sha256"))), file)
        val updater = Updater(this, github, BuildConfig.VERSION_NAME)
        setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
                UpdatePanel(offer, updater = updater) { finish() }
            }
        }
    }
}
