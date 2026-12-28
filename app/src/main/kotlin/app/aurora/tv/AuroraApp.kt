package app.aurora.tv

import android.app.Application
import app.aurora.tv.ui.components.DemoArtFetcher
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowRgb565
import okio.Path.Companion.toOkioPath

class AuroraApp : Application(), SingletonImageLoader.Factory {
    val graph by lazy { Graph(this) }

    init { current = this }

    override fun onCreate() {
        super.onCreate()
        Pulse.born(if (android.os.Build.VERSION.SDK_INT >= 24) android.os.Process.getStartUptimeMillis() else android.os.SystemClock.uptimeMillis())
        graph.warmHome()
    }

    companion object {
        private var current: AuroraApp? = null

        /** A taste signal changed outside a screen with the graph at hand, such as Not interested on a card. */
        fun forgetTaste() { current?.graph?.forgetDiscovery() }
    }

    /**
     * Fire TV sticks have 1 to 2 GB of RAM shared with the video decoder, so
     * the image cache is capped and opaque art decodes at 16 bits per pixel.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(app.aurora.tv.ui.components.ArtSizes.Keys())
                add(OkHttpNetworkFetcherFactory(callFactory = { graph.pictures }))
                add(DemoArtFetcher.Factory())
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.18).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("art").toOkioPath()).maxSizeBytes(256L * 1024 * 1024).build() }
            .allowRgb565(true)
            .build()
}
