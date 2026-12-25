@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.aurora.ios

import app.aurora.silo.DeviceProfile
import app.aurora.silo.offline.Carrier
import app.aurora.silo.offline.Net
import app.aurora.silo.offline.OfflineHost
import app.aurora.silo.offline.OfflineLibrary
import app.aurora.silo.offline.Stage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.files.Path
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.loadValuesAsynchronouslyForKeys
import platform.AVFoundation.playable
import platform.AVFoundation.tracksWithMediaType
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_constrained
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIBackgroundTaskInvalid
import platform.darwin.dispatch_queue_create
import platform.posix.usleep
import kotlin.concurrent.Volatile
import kotlin.coroutines.resume

/**
 * Downloads on an iPhone or iPad: where the files live, which connection there is, and what happens
 * when the app goes out of sight or iOS wakes it. [BackgroundCarrier] moves the files, and the
 * library in the shared core does the rest.
 *
 * The files stay out of iCloud backups: a film is on the server and has no place in 5 GB of backup.
 */
class IosDownloads(private val env: IosEnv, fresh: Boolean) : OfflineHost {
    private val dir = (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/offline_downloads"
    private val appId = NSBundle.mainBundle.bundleIdentifier ?: "app"
    private val refresh = "$appId.downloads"
    private val mover: BackgroundCarrier
    val library: OfflineLibrary

    override val carrier: Carrier get() = mover

    @Volatile private var visible = false
    /** Null until iOS has told which connection there is, a moment after the start. */
    @Volatile private var link: Net? = null
    private val monitor = nw_path_monitor_create()

    init {
        val files = NSFileManager.defaultManager
        if (fresh) files.removeItemAtPath(dir, null)
        files.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        NSURL.fileURLWithPath(dir).setResourceValue(NSNumber(bool = true), NSURLIsExcludedFromBackupKey, null)
        mover = BackgroundCarrier("$appId.transfers", dir, fresh)
        library = if (Launch.has("--small-pieces")) OfflineLibrary(env.silo, env.store, Path(dir), this, pieceOf = { 150_000 })
        else OfflineLibrary(env.silo, env.store, Path(dir), this)
        nw_path_monitor_set_queue(monitor, dispatch_queue_create("$appId.link", null))
        nw_path_monitor_set_update_handler(monitor) { path ->
            val before = link
            link = when {
                nw_path_get_status(path) != nw_path_status_satisfied -> Net.None
                nw_path_is_expensive(path) || nw_path_is_constrained(path) -> Net.Metered
                else -> Net.Free
            }
            // A connection that returns with the app in view sends what waits and starts what waits.
            if (before == Net.None && link != Net.None && visible) sync()
        }
        nw_path_monitor_start(monitor)
        val centre = NSNotificationCenter.defaultCenter
        centre.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ -> visible = true; sync() }
        centre.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { _ -> visible = false; left() }
        BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(refresh, null) { task ->
            task ?: return@registerForTaskWithIdentifier
            task.expirationHandler = { task.setTaskCompletedWithSuccess(false) }
            env.scope.launch { sync(); settle(20_000); again(); task.setTaskCompletedWithSuccess(true) }
        }
    }

    private fun sync() { if (!env.demo) env.scope.launch(Dispatchers.Default) { runCatching { library.sync() }.onFailure { println("downloads: sync: ${it::class.simpleName}") } } }

    override fun net(): Net {
        if (Launch.has("--no-network")) return Net.None
        var waited = 0
        while (link == null && waited < 300) { usleep(10_000u); waited += 10 }
        return link ?: Net.Free
    }

    override fun freeBytes(): Long {
        val told = NSURL.fileURLWithPath(dir).resourceValuesForKeys(listOf(NSURLVolumeAvailableCapacityForImportantUsageKey), null)?.get(NSURLVolumeAvailableCapacityForImportantUsageKey) as? NSNumber
        // A simulator answers 0 to that question.
        return told?.longLongValue?.takeIf { it > 0 }
            ?: (NSFileManager.defaultManager.attributesOfFileSystemForPath(dir, null)?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue ?: 0
    }

    override fun wholeBytes(): Long = (NSFileManager.defaultManager.attributesOfFileSystemForPath(dir, null)?.get(platform.Foundation.NSFileSystemSize) as? NSNumber)?.longLongValue ?: 0

    override fun device(): DeviceProfile = IosCapabilities.measure(env.version)

    /** Asks the player's own reader: a file it does not play is not a download. */
    override suspend fun opens(path: String): Boolean {
        val asset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(path), null)
        return withTimeoutOrNull(30_000) {
            suspendCancellableCoroutine { c ->
                asset.loadValuesAsynchronouslyForKeys(listOf("playable", "tracks")) { if (c.isActive) c.resume(asset.playable && asset.tracksWithMediaType(AVMediaTypeVideo).isNotEmpty()) }
            }
        } ?: false
    }

    override fun start() {
        if (library.isRunning) return
        env.scope.launch(Dispatchers.Default) {
            runCatching { library.work() }.onFailure {
                println("downloads: run: ${it::class.simpleName}")
                delay(30_000)
                if (visible) start()
            }
        }
    }

    private fun making() = library.book.value.items.any { it.stage == Stage.Preparing }

    /** Waits until everything that landed is in its place, [atMost] milliseconds. */
    private suspend fun settle(atMost: Long) {
        withTimeoutOrNull(atMost) { delay(1_500); library.resting.first { it } }
    }

    /** iOS stops the app seconds after it leaves the screen. The transfers go on; what is in hand gets the half minute there is. */
    private fun left() {
        if (library.book.value.items.none { it.active }) return
        val app = UIApplication.sharedApplication
        var task = UIBackgroundTaskInvalid
        fun end() { if (task != UIBackgroundTaskInvalid) { app.endBackgroundTask(task); task = UIBackgroundTaskInvalid } }
        task = app.beginBackgroundTaskWithExpirationHandler { end() }
        env.scope.launch {
            // A file the server is making: with luck it is ready in this time and goes over.
            withTimeoutOrNull(20_000) { while (making() && !visible) delay(1_000) }
            settle(5_000)
            again()
            end()
        }
    }

    /** A file the server still makes needs a look later. iOS decides when that is; opening the app is the sure way. */
    private fun again() {
        if (!making()) return
        val r = BGAppRefreshTaskRequest(refresh)
        r.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(5 * 60.0)
        BGTaskScheduler.sharedScheduler.submitTaskRequest(r, null)
    }

    /** iOS started or woke the app because the transfers are through. [done] tells it that the app may sleep again. */
    fun woken(done: () -> Unit) {
        env.scope.launch {
            withTimeoutOrNull(5_000) { mover.delivered.receive() }
            start()
            settle(18_000)
            again()
            done()
        }
    }
}
