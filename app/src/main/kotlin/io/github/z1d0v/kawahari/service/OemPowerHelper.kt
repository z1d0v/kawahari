package io.github.z1d0v.kawahari.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import java.util.Locale

enum class PhoneOemFamily(val displayName: String, val aggressiveBackgroundKiller: Boolean) {
    SAMSUNG("Samsung OneUI", true),
    XIAOMI("Xiaomi / HyperOS", true),
    ONEPLUS_OPPO("OnePlus / OPPO / Realme", true),
    HUAWEI_HONOR("Huawei / Honor", true),
    VIVO("vivo / iQOO", true),
    SONY("Sony Xperia", false),
    GOOGLE("Google Pixel", false),
    OTHER("Android", false),
}

data class OemPowerStatus(
    val oem: PhoneOemFamily,
    val ignoringBatteryOptimizations: Boolean,
    val shouldPromptUnrestricted: Boolean,
)

/**
 * Multi-OEM Android background resilience helper.
 * Detects battery-optimization restrictions on OEMs known to throttle locked-pocket BLE / Wi-Fi Direct
 * services (Samsung OneUI, Xiaomi HyperOS/MIUI, OnePlus/OPPO/Realme, Huawei/Honor, vivo) and opens
 * Play-Store-safe system settings screens without requesting sensitive battery-exemption permissions.
 */
object OemPowerHelper {

    fun detectOem(manufacturer: String = Build.MANUFACTURER.orEmpty()): PhoneOemFamily {
        val m = manufacturer.lowercase(Locale.US)
        return when {
            "samsung" in m -> PhoneOemFamily.SAMSUNG
            "xiaomi" in m || "redmi" in m || "poco" in m -> PhoneOemFamily.XIAOMI
            "oneplus" in m || "oppo" in m || "realme" in m -> PhoneOemFamily.ONEPLUS_OPPO
            "huawei" in m || "honor" in m -> PhoneOemFamily.HUAWEI_HONOR
            "vivo" in m || "iqoo" in m -> PhoneOemFamily.VIVO
            "sony" in m -> PhoneOemFamily.SONY
            "google" in m -> PhoneOemFamily.GOOGLE
            else -> PhoneOemFamily.OTHER
        }
    }

    fun inspect(context: Context): OemPowerStatus {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoring = runCatching { pm?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(true)
        val oem = detectOem()
        return OemPowerStatus(
            oem = oem,
            ignoringBatteryOptimizations = ignoring,
            shouldPromptUnrestricted = !ignoring && oem.aggressiveBackgroundKiller,
        )
    }

    fun openBatterySettings(context: Context) {
        val pkgUri = Uri.fromParts("package", context.packageName, null)
        val candidates = listOf(
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        for (intent in candidates) {
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return
            }
        }
    }
}
