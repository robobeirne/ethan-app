package app.aurora.ios

import androidx.compose.ui.window.ComposeUIViewController
import app.aurora.touch.TouchApp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

/**
 * The app's only screen, for the Swift side to show. Swift calls it as
 * `MainKt.MainViewController(brandName:version:builtInServer:brandKey:)`.
 * [builtInServer] is empty unless the brand builds a server address into the app.
 */
fun MainViewController(brandName: String, version: String, builtInServer: String, brandKey: String): UIViewController {
    val env = IosEnv(brandName, version, builtInServer, brandKey)
    openDemoIfAsked(env)
    SingletonImageLoader.setSafe { context ->
        ImageLoader.Builder(context).components { add(KtorNetworkFetcherFactory(httpClient = { env.images })) }.build()
    }
    return ComposeUIViewController { TouchApp(env) }.also { env.host = it }
}

/**
 * Screenshot runs start the app with --demo-home: the demo library opens on its first profile.
 * The demo holds only made-up titles, so the switch exposes nothing.
 */
private fun openDemoIfAsked(env: IosEnv) {
    if ("--demo-home" !in NSProcessInfo.processInfo.arguments.map { it.toString() }) return
    env.demo = true
    env.store.profile = runCatching { runBlocking { env.demoCatalog.profiles().first() } }.getOrNull()
}
