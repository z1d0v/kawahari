package io.github.z1d0v.kawahari.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.util.Log
import io.github.z1d0v.kawahari.dash.link.KawasakiDeviceMatcher
import java.util.regex.Pattern

/**
 * Manages one-time Android CompanionDeviceManager (CDM) association & background presence
 * observation for the paired Kawasaki Ninja H2 SX dash so Android wakes Kawahari automatically
 * on ignition even when the phone is locked and the app is closed.
 */
object BikeCompanionHelper {
    private const val TAG = "Kawahari/Dash"

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun getAssociatedAddresses(context: Context): List<String> {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java) ?: return emptyList()
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.myAssociations.mapNotNull { it.deviceMacAddress?.toString()?.uppercase() }
            } else {
                @Suppress("DEPRECATION")
                cdm.associations.map { it.uppercase() }
            }
        }.getOrDefault(emptyList())
    }

    fun isAutoWakeEnabled(context: Context): Boolean = getAssociatedAddresses(context).isNotEmpty()

    /**
     * Re-arms OS device presence observation for every associated Kawasaki MAC address.
     * Safe to call on app startup and immediately after user approves the CDM association dialog.
     */
    fun ensureObservingPresence(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val cdm = context.getSystemService(CompanionDeviceManager::class.java) ?: return false
        val addrs = getAssociatedAddresses(context)
        if (addrs.isEmpty()) return false
        var observedAny = false
        for (mac in addrs) {
            runCatching {
                cdm.startObservingDevicePresence(mac)
                observedAny = true
                Log.i(TAG, "CDM: observing bike presence for $mac")
            }.onFailure { err ->
                Log.w(TAG, "CDM startObservingDevicePresence($mac) failed: ${err.message}")
            }
        }
        return observedAny
    }

    @SuppressLint("MissingPermission")
    fun findBondedBikeMac(context: Context): String? {
        return runCatching {
            val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
            adapter?.bondedDevices
                ?.firstOrNull { dev -> KawasakiDeviceMatcher.isKawasakiDashName(dev.name) }
                ?.address
        }.getOrNull()
    }

    /**
     * Launches Android's official system dialog to associate Kawahari with the bonded Kawasaki H2 SX.
     * Once approved, Android automatically binds [BikeCompanionService] on every ignition cycle.
     */
    fun requestAssociation(
        context: Context,
        onIntentSender: (IntentSender) -> Unit,
        onAlreadyAssociated: () -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val cdm = context.getSystemService(CompanionDeviceManager::class.java)
        if (cdm == null) {
            onFailure("CompanionDeviceManager not available on this device")
            return
        }
        if (isAutoWakeEnabled(context)) {
            ensureObservingPresence(context)
            onAlreadyAssociated()
            return
        }

        val bondedMac = findBondedBikeMac(context)
        val filterBuilder = BluetoothDeviceFilter.Builder()
        if (!bondedMac.isNullOrBlank()) {
            filterBuilder.setAddress(bondedMac)
        } else {
            filterBuilder.setNamePattern(
                Pattern.compile(".*(Kawasaki|Ninja|H2|ZXT|mySPIN).*", Pattern.CASE_INSENSITIVE),
            )
        }

        val request = AssociationRequest.Builder()
            .addDeviceFilter(filterBuilder.build())
            .setSingleDevice(!bondedMac.isNullOrBlank())
            .build()

        val callback = object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) {
                onIntentSender(intentSender)
            }

            @Deprecated("Deprecated in Android 13")
            override fun onDeviceFound(chooserLauncher: IntentSender) {
                onIntentSender(chooserLauncher)
            }

            override fun onAssociationCreated(associationInfo: AssociationInfo) {
                ensureObservingPresence(context)
                onAlreadyAssociated()
            }

            override fun onFailure(error: CharSequence?) {
                onFailure(error?.toString() ?: "Association cancelled")
            }
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                cdm.associate(request, context.mainExecutor, callback)
            } else {
                cdm.associate(request, callback, null)
            }
        }.onFailure { err ->
            onFailure(err.message ?: "Could not start bike association")
        }
    }
}
