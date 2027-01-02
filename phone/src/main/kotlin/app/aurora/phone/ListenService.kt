@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package app.aurora.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.aurora.silo.lounge.Listen
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.lang.ref.WeakReference
import coil3.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** What the notification of listen mode shows and asks for. The player answers. */
internal interface ListenHost {
    val title: String
    val line: String?
    val playing: Boolean
    val art: Bitmap?
    val token: android.media.session.MediaSession.Token?
    fun jump(seconds: Int)
    fun playPause()
    fun dismissed()
}

/**
 * Listen mode out of sight: a foreground service of the media kind, so Android lets the sound play on with the screen
 * locked, and a notification with the three buttons of the lock screen. The player itself stays where it is, in its
 * activity; this only keeps the app awake for it. It ends when the player says so, when its notification is swiped
 * away, and when the app is swiped out of the list of recent apps.
 */
class ListenService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val host = listener?.get()
        when (intent?.action) {
            BACK -> host?.jump(-Listen.JUMP_S)
            FORWARD -> host?.jump(Listen.JUMP_S)
            TOGGLE -> host?.playPause()
            GONE -> { listener = null; host?.dismissed(); leave(); return START_NOT_STICKY }
        }
        // Android asks for the notification within five seconds of the start, whoever started it.
        val shown = runCatching {
            val n = note(this, host)
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NOTE, n)
        }.isSuccess
        if (host == null || !shown) leave()
        return START_NOT_STICKY
    }

    /** Swiped out of the recent apps: nothing of the film goes on. */
    override fun onTaskRemoved(rootIntent: Intent?) { val host = listener?.get(); listener = null; host?.dismissed(); leave() }

    private fun leave() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    internal companion object {
        private const val CHANNEL = "listen"
        const val NOTE = 58
        private const val BACK = "listen.back"
        private const val FORWARD = "listen.forward"
        private const val TOGGLE = "listen.toggle"
        private const val GONE = "listen.gone"
        private var listener: WeakReference<ListenHost>? = null
        /** What the notification last said, so it is written anew only when that changes. */
        private var said: String? = null

        fun start(context: Context, host: ListenHost) {
            listener = WeakReference(host); said = null
            // Started from the Listen button, with the player in sight: Android allows a foreground service then.
            runCatching { context.startForegroundService(Intent(context, ListenService::class.java)) }
        }

        fun stop(context: Context) {
            listener = null; said = null
            runCatching { context.stopService(Intent(context, ListenService::class.java)) }
        }

        /** Writes the notification anew when the title, its picture or play and pause changed. */
        fun refresh(context: Context, host: ListenHost, force: Boolean = false) {
            val now = host.title + "|" + host.line + "|" + host.playing + "|" + (host.art != null)
            if (!force && now == said) return
            said = now
            runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTE, note(context, host)) }
        }

        private fun ask(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getService(context, code, Intent(context, ListenService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun button(context: Context, icon: Int, word: String, action: String, code: Int): Notification.Action =
            Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(context, icon), word, ask(context, action, code)).build()

        internal fun note(context: Context, host: ListenHost?): Notification {
            val notes = context.getSystemService(NotificationManager::class.java)
            notes.createNotificationChannel(NotificationChannel(CHANNEL, "Listening", NotificationManager.IMPORTANCE_LOW).apply { description = "The sound of a film that plays on with the screen locked."; setShowBadge(false) })
            val open = PendingIntent.getActivity(context, 2, Intent(context, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), PendingIntent.FLAG_IMMUTABLE)
            val playing = host?.playing == true
            val b = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_listen).setColor(0xFF36C98D.toInt())
                .setContentTitle(host?.title?.ifBlank { null } ?: "Listening").setContentText(host?.line)
                .setContentIntent(open).setDeleteIntent(ask(context, GONE, 3))
                .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_TRANSPORT)
                .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(playing)
            host?.art?.let { b.setLargeIcon(it) }
            if (host == null) return b.build()
            b.addAction(button(context, R.drawable.ic_listen_back, "Back ${Listen.JUMP_S} seconds", BACK, 4))
            b.addAction(button(context, if (playing) R.drawable.ic_listen_pause else R.drawable.ic_listen_play, if (playing) "Pause" else "Play", TOGGLE, 5))
            b.addAction(button(context, R.drawable.ic_listen_forward, "Forward ${Listen.JUMP_S} seconds", FORWARD, 6))
            b.addAction(button(context, R.drawable.ic_listen_stop, "Stop listening", GONE, 7))
            val style = Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2)
            host.token?.let { style.setMediaSession(it) }
            return b.setStyle(style).build()
        }

        /** The poster, small, for the notification and the lock screen. Read off the main thread, once a title. */
        fun picture(context: Context, url: String, got: (Bitmap) -> Unit) {
            val app = context.applicationContext
            scope.launch {
                runCatching {
                    val result = coil3.SingletonImageLoader.get(app).execute(coil3.request.ImageRequest.Builder(app).data(url).size(384).build())
                    (result as? coil3.request.SuccessResult)?.image?.toBitmap()
                }.getOrNull()?.let(got)
            }
        }

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}

/**
 * The two jump buttons of listen mode for the lock screen of Android 13 and later, which draws its buttons from the
 * media session and not from the notification. They are session commands of our own: the player's own jumps keep the
 * lengths the profile chose.
 */
internal object ListenButtons {
    private val BACK = SessionCommand("listen.back", Bundle.EMPTY)
    private val FORWARD = SessionCommand("listen.forward", Bundle.EMPTY)

    /** Lets the controllers Android trusts ask for the two jumps. [jump] runs on the main thread, as all of the session does. */
    fun callback(jump: (Int) -> Unit): MediaSession.Callback = object : MediaSession.Callback {
        override fun onConnectAsync(session: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<MediaSession.ConnectionResult> =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller).build().let { Futures.immediateFuture(if (controller.isTrusted) letIn(it) else it) }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                BACK.customAction -> jump(-Listen.JUMP_S)
                FORWARD.customAction -> jump(Listen.JUMP_S)
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    /**
     * A trusted controller (Android itself with a headset's keys, the lock screen, this app) keeps what the session gives
     * by itself, play and pause among it, and gains the two jumps. Any other app keeps the little the session gives it.
     * [usual] is the session's own answer for this controller. The older onConnect hands back a placeholder with no
     * commands at all: an answer built on that one took play and pause from every headset and lock screen.
     */
    internal fun letIn(usual: MediaSession.ConnectionResult): MediaSession.ConnectionResult {
        if (!usual.isAccepted) return usual
        return MediaSession.ConnectionResult.AcceptedResultBuilder()
            .setAvailableSessionCommands(usual.availableSessionCommands.buildUpon().add(BACK).add(FORWARD).build())
            .setAvailablePlayerCommands(usual.availablePlayerCommands).build()
    }

    /** The buttons stand beside play and pause while listen mode is on, and go with it. */
    fun show(session: MediaSession?, on: Boolean) {
        session ?: return
        runCatching {
            session.setMediaButtonPreferences(if (!on) emptyList() else listOf(
                CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15).setSessionCommand(BACK).setDisplayName("Back ${Listen.JUMP_S} seconds").setSlots(CommandButton.SLOT_BACK).build(),
                CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_15).setSessionCommand(FORWARD).setDisplayName("Forward ${Listen.JUMP_S} seconds").setSlots(CommandButton.SLOT_FORWARD).build(),
            ))
        }
    }
}
