package app.aurora.ios

import androidx.compose.ui.window.ComposeUIViewController
import app.aurora.touch.TouchApp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController

/** The switches a simulator test starts the app with. */
internal object Launch {
    private val given by lazy { NSProcessInfo.processInfo.arguments.map { it.toString() }.toSet() }
    fun has(name: String): Boolean = name in given
}

private lateinit var env: IosEnv

/**
 * Builds the app's one object graph. Swift calls this when iOS has launched the app, with a screen
 * or without: iOS also starts it out of sight to hand over the downloads that came in.
 * [builtInServer] is empty unless the brand builds a server address into the app.
 */
fun launchApp(brandName: String, version: String, builtInServer: String, brandKey: String) {
    startFreshIfAsked()
    env = IosEnv(brandName, version, builtInServer, brandKey, fresh = Launch.has("--fresh"))
    openDemoIfAsked(env)
}

/** iOS woke the app for its background transfers. [done] must run once the app has dealt with them. */
fun transfersWoke(done: () -> Unit) = env.downloads.woken(done)

/** The app's only screen, for the Swift side to show. */
fun MainViewController(): UIViewController {
    SingletonImageLoader.setSafe { context ->
        ImageLoader.Builder(context).components { add(KtorNetworkFetcherFactory(httpClient = { env.images })) }.build()
    }
    return ComposeUIViewController { TouchApp(env) }.also { env.host = it }
}

/**
 * The simulator tests start the app with --fresh: everything it kept (sign-in, profile, settings)
 * goes, as after a new install, so each test starts at sign-in.
 */
private fun startFreshIfAsked() {
    if (!Launch.has("--fresh")) return
    val id = NSBundle.mainBundle.bundleIdentifier ?: return
    NSUserDefaults.standardUserDefaults.removePersistentDomainForName(id)
}

/**
 * Screenshot runs start the app with --demo-home: the demo library opens on its first profile.
 * The demo holds only made-up titles, so the switch exposes nothing.
 */
private fun openDemoIfAsked(env: IosEnv) {
    if (!Launch.has("--demo-home")) return
    env.demo = true
    env.store.profile = runCatching { runBlocking { env.demoCatalog.profiles().first() } }.getOrNull()
}
