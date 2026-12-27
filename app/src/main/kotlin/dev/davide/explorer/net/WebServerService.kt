package dev.davide.explorer.net

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.davide.explorer.MainActivity

/**
 * Observable server state. A plain Compose-backed singleton: the service owns the
 * socket, the UI just reads this.
 */
object WebServerState {
    var running by mutableStateOf(false)
        internal set

    /** The full URL including the access token, or null when stopped. */
    var url by mutableStateOf<String?>(null)
        internal set
}

/**
 * Keeps the server alive while the app is backgrounded or the screen is off —
 * which is exactly when a transfer is happening.
 */
class WebServerService : Service() {

    private var server: WebServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdown()
                return START_NOT_STICKY
            }
        }

        if (server == null) {
            val address = WebServer.localAddress()
            if (address == null) {
                WebServerState.running = false
                WebServerState.url = null
                stopSelf()
                return START_NOT_STICKY
            }
            val instance = WebServer(Environment.getExternalStorageDirectory())
            try {
                instance.start()
            } catch (e: Exception) {
                WebServerState.running = false
                WebServerState.url = null
                stopSelf()
                return START_NOT_STICKY
            }
            server = instance
            WebServerState.url = "http://$address:${instance.port}/${instance.token}/"
            WebServerState.running = true
        }

        startAsForeground()
        return START_STICKY
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        server?.stop()
        server = null
        WebServerState.running = false
        WebServerState.url = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Wi-Fi transfer", NotificationManager.IMPORTANCE_LOW)
            )
        }

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, WebServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification: Notification = Notification.Builder(this, CHANNEL)
            .setContentTitle("Wi-Fi transfer is on")
            .setContentText(WebServerState.url ?: "Starting…")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val CHANNEL = "wifi_transfer"
        private const val NOTIFICATION_ID = 42
        const val ACTION_STOP = "dev.davide.explorer.STOP_SERVER"

        fun start(context: Context) {
            val intent = Intent(context, WebServerService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, WebServerService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
