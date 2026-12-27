package io.github.z1d0v.kawahari.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.z1d0v.kawahari.dash.link.KawasakiDeviceMatcher

/**
 * Auto-starts RideForegroundService when a bonded Kawasaki / H2 SX Bluetooth dash connects on ignition.
 */
class BikeConnectionReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val name = runCatching { device?.name }.getOrNull()
        if (KawasakiDeviceMatcher.isKawasakiDashName(name)) {
            runCatching {
                RideForegroundService.start(
                    context = context,
                    autoConnectBike = true,
                    fromBackground = true,
                )
            }
        }
    }
}
