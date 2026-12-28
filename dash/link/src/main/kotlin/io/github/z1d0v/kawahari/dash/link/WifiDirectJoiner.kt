package io.github.z1d0v.kawahari.dash.link

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pGroup
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.InetAddress

/**
 * Layer 2 of the Kawasaki H2 SX mySPIN 2.0.9 direct stack:
 * Joins the dash's Wi-Fi Direct group strictly as a client (groupOwnerIntent = 0)
 * using the exact peer deviceName and WPS method (PBC or PIN) negotiated over Bluetooth.
 *
 * Also tracks this phone's own Wi-Fi Direct deviceName (required by the dash during PBC joins)
 * and extracts the P2P network interface name so TCP binds directly to the bike's P2P subnet.
 * All public methods except [isHotspotLikelyEnabled] and [wifiEnabled] run on the main thread.
 */
class WifiDirectJoiner(
    context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onJoined(owner: InetAddress, iface: String)
        fun onJoinFailed(error: String, why: String)
        fun onLost()
        fun onLog(msg: String)
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val manager: WifiP2pManager? =
        appContext.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager

    private var channel: WifiP2pManager.Channel? = null
    private var registered = false

    @Volatile
    private var myDeviceName: String? = null

    private var targetPeerName: String? = null
    private var targetPin: String? = null
    private var connecting = false
    private var joined = false
    private var groupUp = false
    private var attemptId = 0
    private var discoverRetries = 0

    fun myName(): String = myDeviceName?.takeIf { it.isNotBlank() } ?: Build.MODEL

    fun wifiEnabled(): Boolean = runCatching {
        val wm = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wm?.isWifiEnabled == true
    }.getOrDefault(false)

    /**
     * Checks whether the phone's Wi-Fi hotspot is likely enabled (causes Wi-Fi Direct group formation to fail).
     */
    fun isHotspotLikelyEnabled(): Boolean {
        return try {
            val wm = appContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val method = wm.javaClass.getDeclaredMethod("isWifiApEnabled")
            method.isAccessible = true
            (method.invoke(wm) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
    }

    fun start() {
        val mgr = manager ?: return
        if (registered) return
        channel = mgr.initialize(appContext, Looper.getMainLooper()) {
            listener.onLog("P2P channel lost")
        }
        val filter = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            appContext.registerReceiver(receiver, filter)
        }
        registered = true
        requestOwnDeviceName()
    }

    fun stop() {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.removeCallbacks(retryDiscoverRunnable)
        if (registered) {
            runCatching { appContext.unregisterReceiver(receiver) }
            registered = false
        }
        leave()
        runCatching { channel?.close() }
        channel = null
    }

    @SuppressLint("MissingPermission")
    fun join(peerName: String, pin: String?) {
        if (manager == null) {
            fail(ControlProtocol.ERR_INTERNAL, "Wi-Fi Direct unavailable")
            return
        }
        if (isHotspotLikelyEnabled()) {
            fail(ControlProtocol.ERR_INTERNAL, "Phone Hotspot is ON — turn Hotspot OFF for Wi-Fi Direct")
            return
        }
        if (channel == null) start()
        val ch = channel ?: run {
            fail(ControlProtocol.ERR_INTERNAL, "Wi-Fi Direct channel unavailable")
            return
        }

        targetPeerName = peerName
        targetPin = pin
        joined = false
        connecting = false
        discoverRetries = 0
        val currentAttempt = ++attemptId

        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.removeCallbacks(retryDiscoverRunnable)
        mainHandler.postDelayed(timeoutRunnable, JOIN_TIMEOUT_MS)
        listener.onLog("P2P joining '$peerName' (${if (pin != null) "WPS PIN" else "WPS PBC"})")

        try {
            manager.requestGroupInfo(ch) { group ->
                if (currentAttempt != attemptId) return@requestGroupInfo
                if (group != null && isDashGroup(group)) {
                    listener.onLog("P2P already in dash group '${group.owner?.deviceName}'")
                    manager.requestConnectionInfo(ch) { info ->
                        if (currentAttempt == attemptId) onGroupUp(info, group)
                    }
                } else if (group != null) {
                    listener.onLog("P2P leaving stale group first")
                    manager.removeGroup(ch, actionListener("removeGroup") { discover() })
                } else {
                    discover()
                }
            }
        } catch (_: SecurityException) {
            fail(ControlProtocol.ERR_INTERNAL, "Missing NEARBY_WIFI_DEVICES / Location permission")
        }
    }

    @SuppressLint("MissingPermission")
    fun leave() {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.removeCallbacks(retryDiscoverRunnable)
        val wasActive = groupUp || joined || connecting
        attemptId++
        targetPeerName = null
        targetPin = null
        joined = false
        groupUp = false
        connecting = false
        if (wasActive) listener.onLost()
        val mgr = manager
        val ch = channel
        if (wasActive && mgr != null && ch != null) {
            runCatching { mgr.cancelConnect(ch, null) }
            runCatching { mgr.removeGroup(ch, null) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun discover() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (targetPeerName == null || joined || connecting) return
        val currentAttempt = attemptId
        try {
            mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    listener.onLog("P2P peer discovery started")
                    // Multi-OEM resilience (Samsung OneUI / Xiaomi HyperOS / OnePlus):
                    // if no matching peer shows up quickly, trigger a quiet follow-up scan before timeout.
                    if (currentAttempt == attemptId && !joined && !connecting && discoverRetries < MAX_DISCOVER_RETRIES) {
                        mainHandler.removeCallbacks(retryDiscoverRunnable)
                        mainHandler.postDelayed(retryDiscoverRunnable, DISCOVER_REPOLL_MS)
                    }
                }

                override fun onFailure(reason: Int) {
                    if (currentAttempt == attemptId && !joined && !connecting && discoverRetries < MAX_DISCOVER_RETRIES) {
                        discoverRetries++
                        val delayMs = 1_200L * discoverRetries
                        listener.onLog("P2P discoverPeers busy/failed (code $reason) — retry $discoverRetries/$MAX_DISCOVER_RETRIES in ${delayMs}ms")
                        mainHandler.removeCallbacks(retryDiscoverRunnable)
                        mainHandler.postDelayed(retryDiscoverRunnable, delayMs)
                    } else {
                        listener.onLog("P2P discoverPeers failed (code $reason) — waiting for timeout")
                    }
                }
            })
        } catch (_: SecurityException) {
            fail(ControlProtocol.ERR_INTERNAL, "Missing Wi-Fi Direct permission")
        }
    }

    private val retryDiscoverRunnable = Runnable {
        if (joined || connecting || targetPeerName == null) return@Runnable
        if (discoverRetries >= MAX_DISCOVER_RETRIES) return@Runnable
        discoverRetries++
        listener.onLog("P2P re-scanning for '$targetPeerName' (attempt $discoverRetries/$MAX_DISCOVER_RETRIES)")
        discover()
    }

    @SuppressLint("MissingPermission")
    private fun onPeers(devices: Collection<WifiP2pDevice>) {
        val peer = targetPeerName ?: return
        if (joined || connecting) return
        val mgr = manager ?: return
        val ch = channel ?: return

        val match = devices.firstOrNull { d -> peer == d.deviceName } ?: return
        if (match.status == WifiP2pDevice.INVITED) {
            connecting = true
            return
        }
        if (match.status != WifiP2pDevice.AVAILABLE) return

        val cfg = WifiP2pConfig().apply {
            deviceAddress = match.deviceAddress
            groupOwnerIntent = 0 // Dash is ALWAYS Group Owner
            wps = WpsInfo().apply {
                val p = targetPin
                if (!p.isNullOrBlank()) {
                    setup = WpsInfo.KEYPAD
                    pin = p
                } else {
                    setup = WpsInfo.PBC
                }
            }
        }

        connecting = true
        listener.onLog("P2P peer found (${match.deviceName}) — connecting")
        try {
            mgr.connect(ch, cfg, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    listener.onLog("P2P connect invitation sent")
                }

                override fun onFailure(reason: Int) {
                    connecting = false
                    fail(ControlProtocol.ERR_UNAUTHORISED, "P2P connect failed (code $reason)")
                }
            })
        } catch (_: SecurityException) {
            connecting = false
            fail(ControlProtocol.ERR_INTERNAL, "Missing Wi-Fi Direct permission")
        }
    }

    @Suppress("DEPRECATION")
    private fun onConnectionChanged(intent: Intent) {
        val info: WifiP2pInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO, WifiP2pInfo::class.java)
        } else {
            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_INFO)
        }
        val group: WifiP2pGroup? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_GROUP, WifiP2pGroup::class.java)
        } else {
            intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_GROUP)
        }

        val formed = info != null && info.groupFormed
        if (!formed || (groupUp && (group == null || !isDashGroup(group)))) {
            attemptId++
        }
        if (groupUp && (!formed || group == null || !isDashGroup(group))) {
            listener.onLog("P2P group lost or changed")
            joined = false
            groupUp = false
            listener.onLost()
            return
        }
        if (formed && group != null && targetPeerName != null && !joined) {
            if (isDashGroup(group)) {
                onGroupUp(info, group)
            } else if (connecting) {
                fail(ControlProtocol.ERR_WRONG_WLAN, "Joined unexpected Wi-Fi Direct group")
            }
        }
    }

    private fun isDashGroup(group: WifiP2pGroup): Boolean {
        val peer = targetPeerName ?: return false
        return !group.isGroupOwner && group.owner != null && peer == group.owner.deviceName
    }

    private fun onGroupUp(info: WifiP2pInfo?, group: WifiP2pGroup) {
        val ownerAddr = info?.groupOwnerAddress ?: return
        val iface = group.`interface`
        if (!info.groupFormed || info.isGroupOwner || !isDashGroup(group) || iface.isNullOrBlank()) return
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.removeCallbacks(retryDiscoverRunnable)
        connecting = false
        if (joined) return
        joined = true
        groupUp = true
        listener.onLog("P2P joined (GO=${ownerAddr.hostAddress}, iface=$iface)")
        listener.onJoined(ownerAddr, iface)
    }

    private fun fail(error: String, why: String) {
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.removeCallbacks(retryDiscoverRunnable)
        listener.onLog("P2P join failed: $why")
        listener.onJoinFailed(error, why)
    }

    private val timeoutRunnable = Runnable {
        if (joined) return@Runnable
        connecting = false
        val (wifiAp, ssid) = BikePreflightInspector.inspectConnectedWifiAp(appContext)
        val why = if (wifiAp) {
            val label = ssid?.let { "'$it'" } ?: "active Wi-Fi AP"
            "Disconnect from $label (keep Wi-Fi ON) — blocking H2 SX Wi-Fi Direct"
        } else {
            "No Wi-Fi Direct group formed within ${JOIN_TIMEOUT_MS / 1000}s"
        }
        fail(ControlProtocol.ERR_TIMEOUT, why)
    }

    @SuppressLint("MissingPermission")
    private fun requestOwnDeviceName() {
        val mgr = manager ?: return
        val ch = channel ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                mgr.requestDeviceInfo(ch) { dev ->
                    if (!dev?.deviceName.isNullOrBlank()) {
                        myDeviceName = dev?.deviceName
                    }
                }
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Suppress("DEPRECATION")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                    val me: WifiP2pDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE, WifiP2pDevice::class.java)
                    } else {
                        intent.getParcelableExtra(WifiP2pManager.EXTRA_WIFI_P2P_DEVICE)
                    }
                    if (!me?.deviceName.isNullOrBlank()) {
                        myDeviceName = me?.deviceName
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    val ch = channel ?: return
                    if (targetPeerName == null) return
                    runCatching {
                        manager?.requestPeers(ch) { list -> onPeers(list.deviceList) }
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    onConnectionChanged(intent)
                }
            }
        }
    }

    private fun actionListener(name: String, then: () -> Unit) = object : WifiP2pManager.ActionListener {
        override fun onSuccess() = then()
        override fun onFailure(reason: Int) {
            listener.onLog("P2P $name failed (code $reason)")
            then()
        }
    }

    companion object {
        const val JOIN_TIMEOUT_MS = 20_000L
        private const val DISCOVER_REPOLL_MS = 5_000L
        private const val MAX_DISCOVER_RETRIES = 3
    }
}
