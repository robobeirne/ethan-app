package app.aurora.tv.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import app.aurora.tv.Brand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException

/** One answer of the system about an install under way. */
data class InstallStatus(val code: Int, val detail: String? = null, val confirm: Intent? = null)

/** Android's install sessions, as [InstallFlow] uses them. */
interface InstallSessions {
    /** Hands [file] over, with its [CompilePlan] when [plan] is set and there is one. The answers come from [next]. */
    suspend fun commit(file: File, plan: Boolean)
    /** The next answer, or null when none comes within [ms]. */
    suspend fun next(ms: Long): InstallStatus?
    fun abandon()
}

/** The screen that asks for the install: it opens the system's window and sees when that window covers it. */
interface InstallHost {
    /** False when no window answers [intent]. */
    fun open(intent: Intent): Boolean
    /** True once another window stands in front of the app, false when none does within [ms]. */
    suspend fun covered(ms: Long): Boolean
    /** Returns when the app is in front again. */
    suspend fun back()
}

/**
 * Installs an update and says how it went. Up to 0.49.0 the app sent the file to the system with a
 * plain "open this" and heard nothing back: an installer that never opened looked like nothing at all.
 *
 * A session answers. The system first asks the viewer (its own window), then reports the result. A
 * Fire TV on which that window does not appear gets the old way once. When neither opens, the
 * viewer reads so, with what to do next.
 *
 * A finished install is never seen here: the system ends the app to replace it.
 */
class InstallFlow(private val sessions: InstallSessions, private val host: InstallHost, private val oldWay: (File) -> Intent) {
    /** Runs until the install fails or stops, and returns why. [installing] is called once the viewer has agreed. */
    suspend fun run(file: File, installing: () -> Unit = {}): String = attempt(file, true, installing) ?: attempt(file, false, installing).orEmpty()

    /** One try. Null: refused, and the compile plan is the one thing to leave out before the next. An update must never fail for it. */
    private suspend fun attempt(file: File, plan: Boolean, installing: () -> Unit): String? {
        fun answer(s: InstallStatus) = if (plan && s.code == PackageInstaller.STATUS_FAILURE_INVALID) null else reason(s)
        try {
            sessions.commit(file, plan)
        } catch (e: IOException) {
            return "The update could not be handed to Fire TV. ${e.message.orEmpty()}".trim()
        } catch (e: SecurityException) {
            return "Fire TV does not let ${Brand.NAME} install apps. ${e.message.orEmpty()}".trim()
        }
        val first = sessions.next(ANSWER_MS)
        if (first != null && first.code != PackageInstaller.STATUS_PENDING_USER_ACTION) return answer(first)
        val confirm = first?.confirm
        if (confirm != null && host.open(confirm) && host.covered(WINDOW_MS)) {
            host.back()
            // Install and Cancel both close the window. Cancel answers at once; after Install the app
            // stays in front for the seconds it takes to be replaced.
            sessions.next(CANCEL_MS)?.let { return answer(it) }
            installing()
            val last = sessions.next(INSTALL_MS) ?: return "Fire TV gave no answer. The update is not installed."
            return answer(last)
        }
        sessions.abandon()
        if (host.open(oldWay(file)) && host.covered(WINDOW_MS)) {
            host.back()
            return CLOSED
        }
        return NO_WINDOW
    }

    companion object {
        /** Copying is done by then: this is only the system's check of the file. */
        const val ANSWER_MS = 20_000L
        /** A Fire TV Stick Lite takes a few seconds to open a system window. */
        const val WINDOW_MS = 8_000L
        const val CANCEL_MS = 1_500L
        const val INSTALL_MS = 60_000L
        const val CLOSED = "Fire TV's install window closed before the update was installed."
        const val NO_WINDOW = "Fire TV did not open its install window. Restart the Fire TV and try again."

        fun reason(s: InstallStatus): String {
            val text = when (s.code) {
                PackageInstaller.STATUS_SUCCESS -> return "The update is installed. Open ${Brand.NAME} again from your apps."
                PackageInstaller.STATUS_FAILURE_ABORTED -> return CLOSED
                PackageInstaller.STATUS_FAILURE_BLOCKED -> "Fire TV blocked the install."
                PackageInstaller.STATUS_FAILURE_STORAGE -> "This Fire TV has too little free space for the update."
                PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This version does not run on this Fire TV."
                else -> "Fire TV refused the update."
            }
            return if (s.detail.isNullOrBlank()) text else "$text It says: ${s.detail.trim().take(160)}"
        }
    }
}

/** The real sessions. One at a time: a new one drops what an earlier try left behind. */
class SystemSessions(private val context: Context) : InstallSessions {
    private val installer = context.packageManager.packageInstaller
    private var id = -1

    override suspend fun commit(file: File, plan: Boolean) = withContext(Dispatchers.IO) {
        installer.mySessions.forEach { s -> runCatching { installer.abandonSession(s.sessionId) } }
        while (answers.tryReceive().isSuccess) Unit
        val list = if (plan) CompilePlan.of(file, Build.VERSION.SDK_INT) else null
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length() + (list?.size ?: 0))
        }
        id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("update.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out, 256 * 1024) }
                s.fsync(out)
            }
            // Under the app's own name with this ending the system takes it for the list, and compiles by it before it says the install is done.
            if (list != null) s.openWrite("update.dm", 0, list.size.toLong()).use { out -> out.write(list); s.fsync(out) }
            // The system fills in the answer, so the intent has to be mutable. It names our own, closed receiver.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(context, id, answerTo(context), flags).intentSender)
        }
    }

    override suspend fun next(ms: Long): InstallStatus? = withTimeoutOrNull(ms) {
        var a = answers.receive()
        while (a.first != id) a = answers.receive() // an earlier try, dropped just now
        a.second
    }

    override fun abandon() { runCatching { installer.abandonSession(id) } }

    internal companion object {
        val answers = Channel<Pair<Int, InstallStatus>>(Channel.UNLIMITED)

        /**
         * Where the system sends its answers. The viewer waits for them, so they go ahead of its background messages: a TV just
         * switched on has a queue of those. Behind it the install window opened after 9 seconds, and a Cancel stayed unheard for more than 30.
         */
        fun answerTo(context: Context): Intent = Intent(context, InstallReceiver::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
    }
}

/** Takes the system's answers about [SystemSessions]. Not exported: only our own PendingIntent reaches it. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SystemSessions.answers.trySend(
            intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) to InstallStatus(
                intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java),
            ),
        )
    }
}
