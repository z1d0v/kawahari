package io.github.z1d0v.kawahari.dash.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

data class BikePreflightState(
    val hasBikePermissions: Boolean,
    val bluetoothEnabled: Boolean,
    val wifiEnabled: Boolean,
    val wifiNetworkConnected: Boolean = false,
    val wifiNetworkName: String? = null,
    val hotspotOn: Boolean,
    val pairedBikeName: String?,
    val stockSpinEnabled: Boolean = false,
)

/**
 * Read-only radio, Wi-Fi AP, and Bluetooth bonding inspector for pre-flight checks before starting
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

        val wifiMgr = runCatching {
            context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        }.getOrNull()
        val wifiOn = runCatching { wifiMgr?.isWifiEnabled == true }.getOrDefault(false)

        val (wifiNetConnected, wifiSsid) = if (wifiOn) {
            inspectConnectedWifiAp(context.applicationContext, wifiMgr)
        } else {
            false to null
        }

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
            wifiNetworkConnected = wifiNetConnected,
            wifiNetworkName = wifiSsid,
            hotspotOn = hotspotOn,
            pairedBikeName = pairedBikeName,
            stockSpinEnabled = stockSpinEnabled,
        )
    }

    /**
     * Detects whether the phone is currently joined to a normal Wi-Fi access point (STA `wlan0`,
     * e.g. home or garage Wi-Fi), which frequently blocks Wi-Fi Direct (`p2p-wlan0-0`) group
     * formation on Android devices. Explicitly ignores P2P interfaces (`p2p*`).
     */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun inspectConnectedWifiAp(context: Context, wifiMgr: WifiManager? = null): Pair<Boolean, String?> {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false to null
            val networks = cm.allNetworks
            var foundAp = false
            var ssid: String? = null
            for (net in networks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
                val linkProps = cm.getLinkProperties(net)
                val iface = linkProps?.interfaceName.orEmpty()
                if (iface.startsWith("p2p", ignoreCase = true)) continue
                foundAp = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val info = caps.transportInfo as? WifiInfo
                    val clean = cleanSsid(info?.ssid)
                    if (clean != null) ssid = clean
                }
            }
            if (foundAp && ssid == null) {
                val wm = wifiMgr ?: (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                ssid = runCatching { cleanSsid(wm?.connectionInfo?.ssid) }.getOrNull()
            }
            foundAp to ssid
        }.getOrDefault(false to null)
    }

    private fun cleanSsid(raw: String?): String? {
        val trimmed = raw?.trim()?.removeSurrounding("\"")?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.equals("<unknown ssid>", ignoreCase = true) || trimmed == "0x") {
            return null
        }
        return trimmed
    }

    const val STOCK_SPIN_PACKAGE = "jp.co.khi.mce.kawasakispin"
}
