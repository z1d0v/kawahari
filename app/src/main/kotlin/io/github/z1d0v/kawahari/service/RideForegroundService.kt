package io.github.z1d0v.kawahari.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.z1d0v.kawahari.KawahariApplication
import io.github.z1d0v.kawahari.ui.MainActivity

/**
 * Foreground service that owns standalone turn-by-turn phone navigation and/or H2 SX dash streaming
 * while the screen is locked or Kawahari is in the background.
 */
class RideForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val autoConnectBike = intent?.getBooleanExtra(EXTRA_AUTO_CONNECT_BIKE, false) == true
        val fromBackground = intent?.getBooleanExtra(EXTRA_FROM_BACKGROUND, false) == true
        val notification = buildNotification(autoConnectBike)
        if (!promoteToForegroundSafely(notification, autoConnectBike, fromBackground)) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        val controller = (application as KawahariApplication).container.rideController
        controller.setServiceActive(true)
        if (autoConnectBike) {
            // Never reset an already-active BT/P2P handshake when woken by ACL_CONNECTED or CDM!
            controller.startDirectBikeLink(forceRestart = !fromBackground)
        }

        return START_STICKY
    }

    /**
     * Android 14/15+ (targetSdk 35) strictly forbids starting a `location` foreground service from
     * a background BroadcastReceiver / CompanionDeviceService unless ACCESS_BACKGROUND_LOCATION is
     * granted, whereas `connectedDevice` IS explicitly exempt on Bluetooth ACL / CDM wake.
     * Uses a defensive fallback chain so `startForeground` can never crash the app.
     */
    private fun promoteToForegroundSafely(
        notification: Notification,
        autoConnectBike: Boolean,
        fromBackground: Boolean,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return runCatching {
                startForeground(NOTIFICATION_ID, notification)
                true
            }.getOrDefault(false)
        }

        val hasLoc = hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) ||
            hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION)
        val hasBgLoc = hasPerm(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        val hasConnDevice = hasPerm(Manifest.permission.BLUETOOTH_CONNECT) ||
            hasPerm(Manifest.permission.NEARBY_WIFI_DEVICES)

        val allowLocationFgs = hasLoc && (!fromBackground || hasBgLoc)
        val candidates = buildList {
            var combined = 0
            if (allowLocationFgs) combined = combined or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            if (autoConnectBike && hasConnDevice) combined = combined or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            if (combined != 0) add(combined)
            if (hasConnDevice && combined != ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) {
                add(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            }
            if (allowLocationFgs && combined != ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) {
                add(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            }
        }

        for (type in candidates) {
            val ok = runCatching {
                startForeground(NOTIFICATION_ID, notification, type)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private fun hasPerm(p: String): Boolean =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        val controller = (application as KawahariApplication).container.rideController
        controller.setServiceActive(false)
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld != true) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kawahari:ride-link").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // 6 h safety cap
            }
        }
        if (wifiLock?.isHeld != true) {
            runCatching {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                wifiLock = wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "kawahari:dash-p2p")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        try {
            wifiLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
        }
        wifiLock = null
    }

    private fun ensureChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        // Remove legacy louder channel so existing installs immediately move to the silent hidden channel
        runCatching { mgr.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kawahari Active Session",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(bikeLinkMode: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val contentText = if (bikeLinkMode) "H2 SX dash link active" else "Navigation active"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Kawahari")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setSilent(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val LEGACY_CHANNEL_ID = "kawahari_ride"
        const val CHANNEL_ID = "kawahari_active_min"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "io.github.z1d0v.kawahari.START_RIDE"
        const val ACTION_STOP = "io.github.z1d0v.kawahari.STOP_RIDE"
        const val EXTRA_AUTO_CONNECT_BIKE = "auto_connect_bike"
        const val EXTRA_FROM_BACKGROUND = "from_background"

        fun start(
            context: Context,
            autoConnectBike: Boolean = false,
            fromBackground: Boolean = false,
        ) {
            val intent = Intent(context, RideForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_AUTO_CONNECT_BIKE, autoConnectBike)
                .putExtra(EXTRA_FROM_BACKGROUND, fromBackground)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RideForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
