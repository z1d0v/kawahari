package io.github.z1d0v.kawahari.service

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.z1d0v.kawahari.KawahariApplication

/**
 * Official Android CompanionDeviceService (API 31+) — the same OS mechanism used by official
 * Kawasaki SPIN to wake Kawahari automatically when the Ninja H2 SX ignition turns ON,
 * even when the phone is locked in a jacket pocket and Kawahari was closed.
 * Automatically tears down the foreground service when the bike shuts off so ZERO persistent
 * notification remains on the phone while idle.
 */
@RequiresApi(Build.VERSION_CODES.S)
class BikeCompanionService : CompanionDeviceService() {

    private var lastWakeMs = 0L
    private var lastDisappearMs = 0L

    @Deprecated("Deprecated in Android 13")
    @Suppress("DEPRECATION")
    override fun onDeviceAppeared(address: String) {
        super.onDeviceAppeared(address)
        wakeBikeLink(label = address)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        super.onDeviceAppeared(associationInfo)
        val label = associationInfo.displayName?.toString()
            ?: associationInfo.deviceMacAddress?.toString()
            ?: "H2 SX"
        wakeBikeLink(label = label)
    }

    @Deprecated("Deprecated in Android 13")
    @Suppress("DEPRECATION")
    override fun onDeviceDisappeared(address: String) {
        super.onDeviceDisappeared(address)
        handleBikeDisappeared(label = address)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        super.onDeviceDisappeared(associationInfo)
        val label = associationInfo.displayName?.toString()
            ?: associationInfo.deviceMacAddress?.toString()
            ?: "H2 SX"
        handleBikeDisappeared(label = label)
    }

    private fun wakeBikeLink(label: String) {
        val now = System.currentTimeMillis()
        if (now - lastWakeMs < 2_000L) return
        lastWakeMs = now

        Log.i(TAG, "CDM: bike appeared ($label) — waking Kawahari direct link")
        runCatching {
            (application as? KawahariApplication)?.container?.dashLink
                ?.logDiagnostic("Auto-wake: bike detected ($label)")
        }
        runCatching {
            RideForegroundService.start(
                context = this,
                autoConnectBike = true,
                fromBackground = true,
            )
        }.onFailure { err ->
            Log.w(TAG, "CDM wake FGS start failed: ${err.message}")
        }
    }

    private fun handleBikeDisappeared(label: String) {
        val now = System.currentTimeMillis()
        if (now - lastDisappearMs < 2_000L) return
        lastDisappearMs = now

        Log.i(TAG, "CDM: bike disappeared ($label)")
        val container = (application as? KawahariApplication)?.container ?: return
        val hasPhoneRoute = container.rideController.state.value.nav.activeRoute != null
        // Bike ignition is OFF: stop direct link & foreground service cleanly so no notification
        // lingers on the phone. Android CDM keeps watching for the next ignition silently.
        container.dashLink.disconnect()
        if (!hasPhoneRoute) {
            runCatching { RideForegroundService.stop(this) }
        }
    }

    companion object {
        private const val TAG = "Kawahari/Dash"
    }
}
