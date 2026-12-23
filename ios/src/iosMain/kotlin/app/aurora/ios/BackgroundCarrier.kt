@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.aurora.ios

import app.aurora.silo.SiloRequest
import app.aurora.silo.offline.Carrier
import app.aurora.silo.offline.Landing
import app.aurora.silo.offline.Piece
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.io.files.Path
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSLog
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskStateCanceling
import platform.Foundation.NSURLSessionTaskStateCompleted
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * iOS moves the files of the downloads: a background session goes on with the app out of sight or
 * ended by the system, and wakes it once everything it holds is through. A viewer who swipes the app
 * away ends the transfers as well. That is Apple's rule, and the next launch hands them over again.
 *
 * What a task brings is told by its description, the only thing that survives a relaunch with it.
 */
internal class BackgroundCarrier(id: String, private val root: String, fresh: Boolean) : Carrier {
    override val landings = Channel<Landing>(Channel.UNLIMITED)
    private val _counts = MutableStateFlow<Map<Piece, Long>>(emptyMap())
    override val counts: StateFlow<Map<Piece, Long>> = _counts.asStateFlow()

    /** One thing at a time: the session's callbacks and everything below that touches [stopped] and [answers] run here. */
    private val queue = NSOperationQueue().apply { maxConcurrentOperationCount = 1 }
    /** Tasks taken back. Whatever they still bring is dropped. */
    private val stopped = mutableSetOf<ULong>()
    private val answers = mutableMapOf<ULong, Landing>()
    /** Signals that iOS has told everything that happened while the app was away. */
    val delivered = Channel<Unit>(Channel.CONFLATED)
    private var settled = false

    private val session = NSURLSession.sessionWithConfiguration(
        NSURLSessionConfiguration.backgroundSessionConfigurationWithIdentifier(id).apply {
            sessionSendsLaunchEvents = true
            discretionary = false
            // A home server sends one file at a time faster than four side by side, and the first title is whole sooner.
            HTTPMaximumConnectionsPerHost = 1
        },
        Ears(), queue,
    )

    init { if (fresh) session.getAllTasksWithCompletionHandler { all -> all?.forEach { drop(it as NSURLSessionTask) } } }

    private fun drop(t: NSURLSessionTask) { stopped += t.taskIdentifier; t.cancel() }

    private fun label(p: Piece, name: String) = listOf(p.key, p.from, p.until ?: "", p.wifiOnly, name).joinToString("|")
    private fun piece(t: NSURLSessionTask): Pair<Piece, String>? = t.taskDescription?.split('|')?.takeIf { it.size == 5 }?.let { f ->
        Piece(f[0], f[1].toLongOrNull() ?: return null, f[2].toLongOrNull(), f[3] == "true") to f[4]
    }

    override suspend fun moving(): Set<Piece> {
        // Right after a launch iOS first tells what landed meanwhile. Asked too soon, it would fetch such a piece twice.
        if (!settled) { delay(1_000); settled = true }
        return suspendCancellableCoroutine { c ->
            session.getAllTasksWithCompletionHandler { all ->
                val on = all.orEmpty().map { it as NSURLSessionTask }
                    .filter { it.taskIdentifier !in stopped && it.state != NSURLSessionTaskStateCanceling && it.state != NSURLSessionTaskStateCompleted }
                    .mapNotNull { piece(it)?.first }.toSet()
                if (c.isActive) c.resume(on)
            }
        }
    }

    override fun carry(piece: Piece, request: SiloRequest, to: Path) {
        val url = NSURL.URLWithString(request.url)
        if (url == null) { landings.trySend(Landing(piece, 0)); return }
        val r = NSMutableURLRequest(url)
        r.setHTTPMethod(request.method)
        request.headers.forEach { (k, v) -> r.setValue(v, forHTTPHeaderField = k) }
        r.setAllowsCellularAccess(!piece.wifiOnly)
        r.setAllowsExpensiveNetworkAccess(!piece.wifiOnly)
        r.setAllowsConstrainedNetworkAccess(!piece.wifiOnly)
        val t = session.downloadTaskWithRequest(r)
        t.taskDescription = label(piece, to.name)
        piece.until?.let { t.countOfBytesClientExpectsToReceive = it - piece.from }
        t.resume()
    }

    override suspend fun stop(key: String): Unit = suspendCancellableCoroutine { c ->
        session.getAllTasksWithCompletionHandler { all ->
            all?.forEach { t -> (t as NSURLSessionTask).let { if (piece(it)?.first?.key == key) drop(it) } }
            _counts.update { now -> now.filterKeys { it.key != key } }
            if (c.isActive) c.resume(Unit)
        }
    }

    private inner class Ears : NSObject(), NSURLSessionDownloadDelegateProtocol {
        /** The file at [didFinishDownloadingToURL] is gone once this returns: it moves to its title's folder first. */
        override fun URLSession(session: NSURLSession, downloadTask: NSURLSessionDownloadTask, didFinishDownloadingToURL: NSURL) {
            val id = downloadTask.taskIdentifier
            if (id in stopped) return
            val (piece, name) = piece(downloadTask) ?: return
            val answer = downloadTask.response as? NSHTTPURLResponse
            val code = answer?.statusCode?.toInt() ?: 0
            _counts.update { it - piece }
            answers[id] = if (code in 200..299) {
                val files = NSFileManager.defaultManager
                val folder = "$root/${piece.key}"
                val to = "$folder/$name"
                files.removeItemAtPath(to, null)
                if (!files.fileExistsAtPath(folder) || !files.moveItemAtURL(didFinishDownloadingToURL, NSURL.fileURLWithPath(to), null)) Landing(piece, 0)
                else Landing(piece, code, answer?.valueForHTTPHeaderField("ETag"), answer?.valueForHTTPHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull())
            } else Landing(piece, code, body = NSData.dataWithContentsOfURL(didFinishDownloadingToURL)?.takeIf { it.length < 65_536u }?.let { NSString.create(it, NSUTF8StringEncoding)?.toString() }.orEmpty())
        }

        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
            val id = task.taskIdentifier
            val answer = answers.remove(id)
            if (id in stopped) return
            val piece = piece(task)?.first ?: return
            _counts.update { it - piece }
            // The only trace of why iOS gave up. No address: an error's own text can hold one.
            if (answer == null) NSLog("Download ${piece.key} from ${piece.from}: ${didCompleteWithError?.domain} ${didCompleteWithError?.code}".replace("%", "%%"))
            landings.trySend(answer ?: Landing(piece, 0))
        }

        override fun URLSession(session: NSURLSession, downloadTask: NSURLSessionDownloadTask, didWriteData: Long, totalBytesWritten: Long, totalBytesExpectedToWrite: Long) {
            if (downloadTask.taskIdentifier in stopped) return
            val piece = piece(downloadTask)?.first ?: return
            _counts.update { it + (piece to totalBytesWritten) }
        }

        override fun URLSessionDidFinishEventsForBackgroundURLSession(session: NSURLSession) { delivered.trySend(Unit) }
    }
}
