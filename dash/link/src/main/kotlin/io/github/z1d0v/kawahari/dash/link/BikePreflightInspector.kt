package io.github.z1d0v.kawahari.dash.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build

data class BikePreflightState(
    val hasBikePermissions: Boolean,
    val bluetoothEnabled: Boolean,
    val wifiEnabled: Boolean,
    val hotspotOn: Boolean,
    val pairedBikeName: String?,
    val stockSpinEnabled: Boolean = false,
)

/**
 * Read-only radio and Bluetooth bonding inspector for pre-flight checks before starting
 * the H2 SX mySPIN direct handshake.
 */
object BikePreflightInspector {

    @SuppressLint("MissingPermission")
    fun inspect(context: Context, hotspotOn: Boolean): BikePreflightState {
        val hasBt = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val hasNearby = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED

        val btAdapter = runCatching {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        }.getOrNull()
        val btOn = runCatching { btAdapter?.isEnabled == true }.getOrDefault(false)

        val wifiOn = runCatching {
            (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.isWifiEnabled == true
        }.getOrDefault(false)

        val pairedBikeName = if (hasBt && btAdapter != null) {
            runCatching {
                btAdapter.bondedDevices
                    ?.firstOrNull { dev -> KawasakiDeviceMatcher.isKawasakiDashName(dev.name) }
                    ?.name
            }.getOrNull()
        } else {
            null
        }

        val stockSpinEnabled = runCatching {
            context.packageManager.getApplicationInfo(STOCK_SPIN_PACKAGE, 0).enabled
        }.getOrDefault(false)

        return BikePreflightState(
            hasBikePermissions = hasBt && hasNearby,
            bluetoothEnabled = btOn,
            wifiEnabled = wifiOn,
            hotspotOn = hotspotOn,
            pairedBikeName = pairedBikeName,
            stockSpinEnabled = stockSpinEnabled,
        )
    }

    const val STOCK_SPIN_PACKAGE = "jp.co.khi.mce.kawasakispin"
}
