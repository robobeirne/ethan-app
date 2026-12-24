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
import java.io.File

/** Debug builds only. The real update page and the real install, on cache/updates/update.apk instead of a download. */
class UpdateProbe : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as AuroraApp).graph
        val apk = File(cacheDir, "updates/update.apk")
        val offer = UpdateCheck.Available(Release("v99.0.0", body = "- A test update"), ReleaseAsset("test.apk", "https://example.invalid/test.apk", apk.length()))
        setContent {
            CompositionLocalProvider(LocalGraph provides graph, LocalNav provides Navigator(Route.Main())) {
                UpdatePanel(offer, ready = apk.takeIf { it.exists() }) { finish() }
            }
        }
    }
}
