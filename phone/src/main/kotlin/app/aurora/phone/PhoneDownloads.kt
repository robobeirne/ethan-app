@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.inspector.MetadataRetriever
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.aurora.silo.DeviceProfile
import app.aurora.silo.offline.LocalDownload
import app.aurora.silo.offline.Net
import app.aurora.silo.offline.OfflineHost
import app.aurora.silo.offline.OfflineLibrary
import app.aurora.silo.offline.OfflineRules
import app.aurora.silo.offline.Outcome
import app.aurora.silo.offline.Stage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Downloads on a phone or tablet: where the files live, which connection there is, and the job that
 * goes on with the app out of sight. The library in the shared core does the rest.
 *
 * Android 14 and later give a transfer the viewer starts a job of its own, with no limit on how long
 * it runs. Earlier versions run it in WorkManager's foreground service. A plain data service is no
 * choice: Android 15 stops one after six hours in a day.
 */
class PhoneDownloads(private val graph: PhoneGraph, private val app: Context) : OfflineHost {
    private val dir = File(app.filesDir, "offline_downloads")
    val library = OfflineLibrary(graph.silo, graph.store, Path(dir.path), this)

    /** True once the first download asks to show its progress. The main screen puts the question. */
    val asksToNotify = MutableStateFlow(false)

    @Volatile private var visible = false
    /** The "Wi-Fi only" the job was scheduled with. Null until this process has seen one. */
    @Volatile private var plannedWifi: Boolean? = null
    private val net = app.getSystemService(ConnectivityManager::class.java)

    init {
        // A connection that returns with the app in view sends what waits and starts what waits.
        runCatching {
            net.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                private var first = true
                override fun onAvailable(network: Network) { if (first) first = false else if (visible) sync() }
            })
        }
    }

    fun inSight(on: Boolean) { visible = on; if (on) sync() }
    val inSight: Boolean get() = visible

    private fun sync() { if (!graph.demo) graph.scope.launch { runCatching { library.sync() }.onFailure { Log.w(TAG, "sync", it) } } }

    override fun net(): Net {
        val now = net.activeNetwork ?: return Net.None
        if (net.getNetworkCapabilities(now) == null) return Net.None
        return if (net.isActiveNetworkMetered) Net.Metered else Net.Free
    }

    override fun freeBytes(): Long = (dir.takeIf { it.exists() } ?: app.filesDir).usableSpace
    override fun wholeBytes(): Long = (dir.takeIf { it.exists() } ?: app.filesDir).totalSpace

    override fun device(): DeviceProfile = PhoneCapabilities.measure(app, BuildConfig.VERSION_NAME)

    /** Reads the file's tracks with the player's own readers: a file they cannot open is not a download. */
    override suspend fun opens(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            MetadataRetriever.Builder(app, MediaItem.fromUri(android.net.Uri.fromFile(File(path)))).build().use { r ->
                val tracks = r.retrieveTrackGroups().get(30, TimeUnit.SECONDS)
                (0 until tracks.length).any { tracks[it].type == C.TRACK_TYPE_VIDEO }
            }
        }.onFailure { Log.w(TAG, "file does not open", it) }.getOrDefault(false)
    }

    override fun start() {
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) asksToNotify.value = true
        // The run under way looks at the list again by itself. Scheduling its job anew would stop it,
        // which is right only when the connection it was given is no longer the one the viewer allows.
        val wifi = library.book.value.settings.wifiOnly
        if (library.isRunning && (plannedWifi ?: wifi) == wifi) return
        plannedWifi = wifi
        // Android refuses a job from out of sight; the next look at the app starts it.
        runCatching { if (Build.VERSION.SDK_INT >= 34) schedule() else enqueue() }.onFailure { Log.w(TAG, "start", it) }
    }

    /** What is still to come, for the system's own estimate. */
    private fun bytesLeft(): Long = library.book.value.items.filter { it.active }.sumOf { (it.bytes - it.done).coerceAtLeast(0) }

    @RequiresApi(34)
    private fun schedule() {
        val wanted = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .apply { if (library.book.value.settings.wifiOnly) addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) }.build()
        val job = JobInfo.Builder(JOB, ComponentName(app, DownloadJob::class.java))
            .setUserInitiated(true)
            .setRequiredNetwork(wanted)
            .setEstimatedNetworkBytes(bytesLeft().takeIf { it > 0 } ?: JobInfo.NETWORK_BYTES_UNKNOWN.toLong(), JobInfo.NETWORK_BYTES_UNKNOWN.toLong())
            .build()
        app.getSystemService(JobScheduler::class.java).schedule(job)
    }

    private fun enqueue() {
        val work = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (library.book.value.settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(app).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, work)
    }

    /** One run of the job: the transfer, with [show] given a fresh notification each second. */
    suspend fun run(show: suspend (Notification) -> Unit): Outcome = coroutineScope {
        val before = done()
        if (plannedWifi == null) plannedWifi = library.book.value.settings.wifiOnly
        val ticker = launch { while (isActive) { show(progress()); delay(1_000) } }
        try { library.work() } finally {
            ticker.cancel()
            if (!visible) announce(library.book.value.items.filter { it.stage == Stage.Done && it.key !in before })
        }
    }

    private fun done() = library.book.value.items.filter { it.stage == Stage.Done }.map { it.key }.toSet()

    // ---------- notifications ----------

    private val notes = app.getSystemService(NotificationManager::class.java)

    private fun builder(): Notification.Builder {
        notes.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW).apply { description = "Progress of films and episodes on their way to this device." })
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_download).setContentIntent(open).setColor(0xFF36C98D.toInt())
    }

    fun progress(): Notification {
        val waiting = library.book.value.items.filter { it.active }
        val now = waiting.firstOrNull { it.stage == Stage.Transferring } ?: waiting.firstOrNull()
        val live = now?.let { library.live.value[it.key] }
        val b = builder().setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_PROGRESS)
            .setContentTitle(now?.let { name(it) } ?: "Downloads")
            .setContentText(now?.let { OfflineRules.line(it, live) } ?: "Downloading")
        if (waiting.size > 1) b.setSubText("${waiting.size - 1} more")
        if (now != null && now.bytes > 0 && now.stage == Stage.Transferring) b.setProgress(1000, ((live?.done ?: now.done) * 1000 / now.bytes).toInt(), false)
        else b.setProgress(0, 0, now != null)
        val pause = PendingIntent.getBroadcast(app, 0, Intent(app, DownloadButtons::class.java), PendingIntent.FLAG_IMMUTABLE)
        return b.addAction(Notification.Action.Builder(null, "Pause", pause).build()).build()
    }

    /** Says what arrived, to a viewer who is somewhere else. */
    private fun announce(items: List<LocalDownload>) {
        if (items.isEmpty()) return
        notes.notify(NOTE_DONE, builder().setAutoCancel(true)
            .setContentTitle(if (items.size == 1) name(items.first()) else "${items.size} downloads are ready")
            .setContentText(if (items.size == 1) "Ready to watch without a connection" else items.joinToString(", ") { name(it) }).build())
    }

    companion object {
        const val TAG = "downloads"
        const val JOB = 7001
        const val WORK = "downloads"
        const val CHANNEL = "downloads"
        const val NOTE = 7001
        const val NOTE_DONE = 7002
        /** The intent of a tapped notification: open the Downloads page. */
        const val OPEN = "app.aurora.phone.DOWNLOADS"

        fun name(d: LocalDownload): String = if (d.isEpisode) listOfNotNull(d.seriesTitle, d.episodeLabel, d.title.takeIf { it.isNotBlank() }).joinToString(" · ") else d.title.ifBlank { "Your film" }
    }
}

/** The transfer on Android 14 and later. The manifest names it on every version, so an older one that starts it gets nothing to do. */
@SuppressLint("SpecifyJobSchedulerIdRange") // the app's only job
class DownloadJob : JobService() {
    private var run: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT < 34) return false
        begin(params)
        return true
    }

    @RequiresApi(34)
    private fun begin(params: JobParameters) {
        val downloads = graph.downloads
        // Android wants the notification within seconds of the start, so it comes first.
        setNotification(params, PhoneDownloads.NOTE, downloads.progress(), JOB_END_NOTIFICATION_POLICY_REMOVE)
        run = graph.scope.launch {
            val end = runCatching { downloads.run { n -> setNotification(params, PhoneDownloads.NOTE, n, JOB_END_NOTIFICATION_POLICY_REMOVE) } }
            if (!isActive) return@launch // stopped by the system, which runs it again
            end.onFailure { Log.w(PhoneDownloads.TAG, "run", it) }
            jobFinished(params, end.getOrNull() != Outcome.Finished)
        }
    }

    /** The connection went, or the system needs the phone: the bytes stay, and the job runs again when it may. */
    override fun onStopJob(params: JobParameters): Boolean {
        run?.cancel()
        return true
    }
}

/** The transfer on Android 8 to 13. */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun getForegroundInfo(): ForegroundInfo = info(applicationContext.graph.downloads.progress())

    private fun info(n: Notification) =
        if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(PhoneDownloads.NOTE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(PhoneDownloads.NOTE, n)

    override suspend fun doWork(): Result {
        // Out of sight Android 12 and 13 refuse the service: the run then has ten minutes, and a later one goes on.
        val end = applicationContext.graph.downloads.run { n -> runCatching { setForeground(info(n)) } }
        return if (end == Outcome.Finished) Result.success() else Result.retry()
    }
}

/** The Pause button on the progress notification. */
class DownloadButtons : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wait = goAsync()
        context.graph.scope.launch { try { context.graph.offline.pauseAll() } finally { wait.finish() } }
    }
}
