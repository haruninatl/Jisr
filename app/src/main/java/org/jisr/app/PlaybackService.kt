package org.jisr.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Shared state and callbacks between the reader and the notification's buttons. */
object PlaybackControl {
    var onPause: (() -> Unit)? = null
    var onPlay: (() -> Unit)? = null
    var onRewind: (() -> Unit)? = null
    var title: String = ""
    var playing: Boolean = false
    var rewindSeconds: Int = 15
}

/**
 * Keeps Jisr alive while it is reading, so the voice carries on with the screen off or another app
 * in front, and gives the notification its buttons (back, pause or play). It does no speaking
 * itself; the ReaderViewModel does.
 */
class PlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var stopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> PlaybackControl.onPause?.invoke()
            ACTION_PLAY -> PlaybackControl.onPlay?.invoke()
            ACTION_REWIND -> PlaybackControl.onRewind?.invoke()
            ACTION_DISMISSED -> {
                // The user swiped the paused notification away: nothing more to keep alive.
                stopping = true
                PlaybackControl.onPause?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        refresh()
        return START_NOT_STICKY
    }

    /** Redraws the notification for the current state: playing (foreground) or paused (kept, removable). */
    fun refresh() {
        if (stopping) return
        createChannel()
        val notification = buildNotification()
        if (PlaybackControl.playing) {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jisr:reading").apply {
                    // Safety net: never hold the CPU awake for more than a few hours.
                    acquire(6 * 60 * 60 * 1000L)
                }
            }
        } else {
            releaseWakeLock()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Reading", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun action(code: Int, name: String): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, PlaybackService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val playing = PlaybackControl.playing
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(if (playing) "Jisr is reading" else "Jisr is paused")
            .setContentText(PlaybackControl.title)
            .setContentIntent(open)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setDeleteIntent(action(3, ACTION_DISMISSED))
            .addAction(android.R.drawable.ic_media_rew, "Back ${PlaybackControl.rewindSeconds} s", action(2, ACTION_REWIND))
            .apply {
                if (playing) addAction(android.R.drawable.ic_media_pause, "Pause", action(1, ACTION_PAUSE))
                else addAction(android.R.drawable.ic_media_play, "Play", action(4, ACTION_PLAY))
            }
            .build()
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (e: Exception) {
            // Already released.
        }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        if (instance === this) instance = null
    }

    companion object {
        private const val CHANNEL_ID = "reading"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_PAUSE = "org.jisr.app.PAUSE"
        private const val ACTION_PLAY = "org.jisr.app.PLAY"
        private const val ACTION_REWIND = "org.jisr.app.REWIND"
        private const val ACTION_DISMISSED = "org.jisr.app.DISMISSED"

        @Volatile
        private var instance: PlaybackService? = null

        /** Shows or updates the notification for the state in [PlaybackControl]. */
        fun refresh(context: Context) {
            val running = instance
            if (running != null) {
                running.refresh()
            } else if (PlaybackControl.playing) {
                try {
                    ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java))
                } catch (e: Exception) {
                    // Reading still works with the screen on if the system refuses.
                }
            }
        }

        fun stop(context: Context) {
            PlaybackControl.playing = false
            try {
                context.stopService(Intent(context, PlaybackService::class.java))
            } catch (e: Exception) {
                // Not running.
            }
        }
    }
}
