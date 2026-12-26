package app.aurora.phone

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.activity.enableEdgeToEdge
import app.aurora.touch.Tab
import app.aurora.touch.TouchApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The app is dark whatever the phone's own theme: light clock, battery and navigation marks, always.
        // Left to the default, a phone in light mode drew them dark on the dark sky.
        val dark = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        opened(intent)
        // The first download asks once whether its progress shows. No is a fine answer: the download goes on.
        val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
        lifecycleScope.launch {
            graph.downloads.asksToNotify.collect { wanted ->
                if (wanted && Build.VERSION.SDK_INT >= 33 && graph.keep[ASKED] == null) { graph.keep[ASKED] = "yes"; ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
        // In Kids mode the grown-ups' doors open with the phone's own lock. What waits behind it runs after the page has come back.
        val lock = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val then = behindLock; behindLock = null; if (r.resultCode == RESULT_OK) then?.invoke() }
        val asks: (() -> Unit) -> Unit = { then ->
            @Suppress("DEPRECATION") // The one way to ask for finger, face or code alike on every Android this app runs on.
            val page = getSystemService(android.app.KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Grown-ups only", "Unlock this device to go on.")
            if (page != null) { behindLock = then; runCatching { lock.launch(page) }.onFailure { behindLock = null; app.aurora.touch.Notice.show("The screen lock did not open. Try again.") } }
        }
        graph.askLock = asks; mine = asks
        // "Make room" with nothing of this app's to delete.
        app.aurora.touch.MakeRoom.settings = { runCatching { startActivity(Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)) } }
        setContent { TouchApp(graph) }
    }

    /** What the screen lock keeps, until it opens. */
    private var behindLock: (() -> Unit)? = null

    private var mine: ((() -> Unit) -> Unit)? = null

    override fun onDestroy() { if (graph.askLock === mine) graph.askLock = null; super.onDestroy() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opened(intent)
    }

    private fun opened(i: Intent?) { if (i?.action == PhoneDownloads.OPEN) graph.asked.value = Tab.Downloads }

    private companion object { const val ASKED = "downloads.notify.asked" }
}
