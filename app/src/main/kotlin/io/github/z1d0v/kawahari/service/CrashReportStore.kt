package io.github.z1d0v.kawahari.service

import android.content.Context
import android.os.Build
import io.github.z1d0v.kawahari.BuildConfig
import io.github.z1d0v.kawahari.core.model.BikeProfileInfo
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Privacy-first local crash recorder & support-report builder.
 * - Captures the most recent uncaught exception strictly on-device (`filesDir/last-crash.txt`).
 * - Redacts 17-character VINs and raw lat/lon coordinates before saving or exporting.
 * - Never phones home automatically; the rider decides if/when to copy a support report.
 */
object CrashReportStore {

    private const val CRASH_FILE_NAME = "last-crash.txt"
    private const val MAX_CRASH_BYTES = 16_384
    private val VIN_REGEX = Regex("""\b[A-HJ-NPR-Z0-9]{17}\b""")
    private val COORD_REGEX = Regex("""-?\d{1,2}\.\d{4,}\s*,\s*-?\d{1,3}\.\d{4,}""")

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { recordCrash(appCtx, thread.name, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun recordCrash(context: Context, threadName: String, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stamp = DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC))
        val raw = buildString {
            appendLine("timestamp=$stamp")
            appendLine("version=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) flavor=${BuildConfig.FLAVOR}")
            appendLine("android=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) oem=${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("thread=$threadName")
            appendLine(sw.toString())
        }
        val clean = sanitize(raw).take(MAX_CRASH_BYTES)
        File(context.filesDir, CRASH_FILE_NAME).writeText(clean)
    }

    fun readLastCrash(context: Context): String? {
        val file = File(context.filesDir, CRASH_FILE_NAME)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun clearLastCrash(context: Context) {
        runCatching { File(context.filesDir, CRASH_FILE_NAME).delete() }
    }

    fun buildSupportBundle(
        context: Context,
        bikeInfo: BikeProfileInfo,
        recentDiagLines: List<String>,
    ): String {
        val power = OemPowerHelper.inspect(context)
        val crash = readLastCrash(context)
        val raw = buildString {
            appendLine("=== Kawahari Diagnostic Report (Zero VIN / Zero GPS) ===")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) [${BuildConfig.FLAVOR}]")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${power.oem.displayName})")
            appendLine("Battery Unrestricted: ${power.ignoringBatteryOptimizations}")
            appendLine("Dedicated Geocoder: ${BuildConfig.KAWAHARI_PHOTON_URL.isNotBlank()}")
            appendLine("Hosted Pack Catalog: ${BuildConfig.KAWAHARI_PACK_CATALOG_URL.isNotBlank()}")
            if (bikeInfo.hasAnyData) {
                appendLine("--- Bike Profile (Zero VIN) ---")
                appendLine("Dash: ${bikeInfo.dashModel ?: "unknown"} · Part: ${bikeInfo.partNumber ?: "—"} · mySPIN: ${bikeInfo.mySpinProtocolVersion ?: "—"}")
                appendLine("Trim: ${bikeInfo.modelProfile.trim} · Market: ${bikeInfo.modelProfile.marketRegion} · KECS: ${bikeInfo.modelProfile.hasKecs} · TPMS: ${bikeInfo.modelProfile.hasTpms}")
                appendLine("Units: ${bikeInfo.units ?: "unknown"} · ClockSync: ${bikeInfo.clockSyncStatus ?: "—"}")
            }
            if (recentDiagLines.isNotEmpty()) {
                appendLine("--- Recent Link Logs (Last 25) ---")
                recentDiagLines.takeLast(25).forEach { appendLine(it) }
            }
            if (crash != null) {
                appendLine("--- Last Local Crash ---")
                appendLine(crash.take(4_000))
            }
        }
        return sanitize(raw)
    }

    internal fun sanitize(input: String): String = input
        .replace(VIN_REGEX, "[VIN-REDACTED]")
        .replace(COORD_REGEX, "[GPS-REDACTED]")
}
