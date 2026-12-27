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
 */
@RequiresApi(Build.VERSION_CODES.S)
class BikeCompanionService : CompanionDeviceService() {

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
        Log.i(TAG, "CDM: bike disappeared ($address)")
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onDeviceDisappeared(associationInfo: AssociationInfo) {
        super.onDeviceDisappeared(associationInfo)
        Log.i(TAG, "CDM: bike disappeared (${associationInfo.displayName ?: associationInfo.deviceMacAddress})")
    }

    private fun wakeBikeLink(label: String) {
        Log.i(TAG, "CDM: bike appeared ($label) — waking Kawahari direct link")
        runCatching {
            (application as? KawahariApplication)?.container?.dashLink
                ?.logDiagnostic("Auto-wake: bike detected ($label) while locked/background")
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

    companion object {
        private const val TAG = "Kawahari/Dash"
    }
}
