package io.github.z1d0v.kawahari.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import io.github.z1d0v.kawahari.KawahariApplication
import io.github.z1d0v.kawahari.ui.MainActivity

/**
 * Foreground service that owns active dash streaming & navigation while the phone screen is locked.
 */
class RideForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        acquireWakeLock()
        val controller = (application as KawahariApplication).container.rideController
        controller.setServiceActive(true)
        if (intent?.getBooleanExtra(EXTRA_AUTO_CONNECT_BIKE, false) == true) {
            controller.startDirectBikeLink()
        }

        return START_STICKY
    }

    override fun onDestroy() {
        val controller = (application as KawahariApplication).container.rideController
        controller.setServiceActive(false)
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kawahari:ride-link").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L) // 6 h safety cap
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kawahari Ride Link",
            NotificationManager.IMPORTANCE_LOW,
        )
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kawahari active")
            .setContentText("Dash render pipeline running (screen-lock safe)")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "kawahari_ride"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "io.github.z1d0v.kawahari.START_RIDE"
        const val ACTION_STOP = "io.github.z1d0v.kawahari.STOP_RIDE"
        const val EXTRA_AUTO_CONNECT_BIKE = "auto_connect_bike"

        fun start(context: Context, autoConnectBike: Boolean = false) {
            val intent = Intent(context, RideForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_AUTO_CONNECT_BIKE, autoConnectBike)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RideForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
