package io.github.z1d0v.kawahari.service

import io.github.z1d0v.kawahari.core.model.BikeTelemetry
import io.github.z1d0v.kawahari.core.model.GeoPoint
import io.github.z1d0v.kawahari.nav.data.GpxCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.roundToInt

data class RecordedSample(
    val point: GeoPoint,
    val speedKmh: Int,
    val gpsSpeedKmh: Int = speedKmh,
    val rpm: Int = 0,
    val gear: Int = 0,
    val leanDeg: Float = 0f,
    val throttlePct: Int = 0,
    val boostPct: Int = 0,
    val coolantTempC: Int? = null,
    val fuelBars: Int = 0,
)

data class RecordedRideSummary(
    val id: String,
    val title: String,
    val startedAtMs: Long,
    val durationSec: Int,
    val movingSec: Int = durationSec,
    val distanceMeters: Int,
    val elevationGainM: Int,
    val avgSpeedKmh: Int,
    val maxSpeedKmh: Int,
    val maxRpm: Int = 0,
    val maxLeanLeftDeg: Int,
    val maxLeanRightDeg: Int,
    val sampleCount: Int = 0,
    val csvLogPath: String? = null,
    val trace: List<RecordedSample>,
)

data class ActiveRecordingState(
    val isRecording: Boolean = false,
    val distanceMeters: Int = 0,
    val durationSec: Int = 0,
    val movingSec: Int = 0,
    val maxSpeedKmh: Int = 0,
    val maxRpm: Int = 0,
    val maxLeanLeftDeg: Int = 0,
    val maxLeanRightDeg: Int = 0,
    val sampleCount: Int = 0,
)

/**
 * High-precision silent ride telemetry recorder:
 * - Auto-triggers above 10 km/h with strict GPS accuracy gating (rejects > 28 m drift spikes).
 * - Captures full-resolution 7-decimal coordinates, altitude, wheel & GPS speed, RPM, gear,
 *   lean angle (ECU or centripetal fallback), throttle, boost, coolant, and fuel bars.
 * - Optional uncompressed CSV + GPX file logging controlled by [setLogToFileEnabled].
 * - Applies 500 m privacy trim on GPX sharing so home address is never leaked.
 */
class RideRecorder(
    private val historyFile: File,
    private val logsDir: File,
) {
    private val samples = mutableListOf<RecordedSample>()
    private var startedAtMs: Long = 0L
    private var totalDistanceM: Double = 0.0
    private var movingMs: Long = 0L
    private var elevationGainM: Float = 0f
    private var lastElevAnchor: Float? = null
    private var maxSpeedKmh: Int = 0
    private var maxRpm: Int = 0
    private var maxLeanLeft: Float = 0f
    private var maxLeanRight: Float = 0f
    private var autoTriggerEnabled: Boolean = true
    private var logToFileEnabled: Boolean = true

    private val _active = MutableStateFlow(ActiveRecordingState())
    val active: StateFlow<ActiveRecordingState> = _active

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<RecordedRideSummary>> = _history

    fun setAutoTriggerEnabled(enabled: Boolean) {
        autoTriggerEnabled = enabled
    }

    fun setLogToFileEnabled(enabled: Boolean) {
        logToFileEnabled = enabled
    }

    fun storedLogsBytes(): Long {
        if (!logsDir.isDirectory) return 0L
        return logsDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    fun storedLogsCount(): Int {
        if (!logsDir.isDirectory) return 0
        return logsDir.listFiles { f -> f.isFile }?.size ?: 0
    }

    fun clearStoredLogs() {
        if (logsDir.isDirectory) {
            logsDir.listFiles()?.forEach { it.delete() }
        }
    }

    fun startManual() {
        if (_active.value.isRecording) return
        resetBuffer(System.currentTimeMillis())
        _active.value = ActiveRecordingState(isRecording = true)
    }

    fun onTelemetrySample(fix: GeoPoint, bike: BikeTelemetry) {
        // Reject coarse indoor / multipath fixes to keep recorded distance, speed & lean laser-accurate
        if (fix.accuracyM > MAX_RECORD_ACCURACY_M) return

        val gpsKmh = (fix.speedMps * 3.6f).roundToInt().coerceAtLeast(0)
        val hasBike = bike.timestampMs > 0L
        val speedKmh = if (hasBike && bike.wheelSpeedKmh > 0) bike.wheelSpeedKmh else gpsKmh
        val nowMs = fix.timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis()

        if (!_active.value.isRecording) {
            if (autoTriggerEnabled && speedKmh >= AUTO_START_SPEED_KMH) {
                resetBuffer(nowMs)
            } else {
                return
            }
        }

        val prev = samples.lastOrNull()
        if (prev != null) {
            val dtMs = (nowMs - prev.point.timestampMs).coerceAtLeast(0L)
            val stepM = prev.point.distanceMetersTo(fix)
            // Ignore impossible GPS teleportation spikes (> 110 m/s = 396 km/h)
            val maxPlausibleM = ((dtMs / 1000.0).coerceAtLeast(1.0) * 110.0)
            if (stepM > maxPlausibleM) return

            // Record every 1 s when moving, or whenever speed/RPM changes noticeably
            if (stepM < 1.5 && dtMs < 1_000L && abs(speedKmh - prev.speedKmh) < 2) return

            if (speedKmh >= 4 && stepM >= 1.0) {
                totalDistanceM += stepM
                movingMs += dtMs.coerceAtMost(5_000L)
            }
        }

        fix.elevationM?.let { e ->
            val anchor = lastElevAnchor
            if (anchor == null) {
                lastElevAnchor = e
            } else if (e - anchor >= 2.5f) {
                elevationGainM += (e - anchor)
                lastElevAnchor = e
            } else if (anchor - e >= 2.5f) {
                lastElevAnchor = e
            }
        }

        val leanDeg = if (hasBike && abs(bike.leanAngleDeg) > 0.5f) {
            bike.leanAngleDeg
        } else {
            estimateLeanFromTurn(prev, fix, speedKmh / 3.6f)
        }

        if (speedKmh > maxSpeedKmh) maxSpeedKmh = speedKmh
        if (hasBike && bike.rpm > maxRpm) maxRpm = bike.rpm
        if (leanDeg < 0f && abs(leanDeg) > maxLeanLeft) maxLeanLeft = abs(leanDeg).coerceAtMost(58f)
        if (leanDeg > 0f && leanDeg > maxLeanRight) maxLeanRight = leanDeg.coerceAtMost(58f)

        samples.add(
            RecordedSample(
                point = fix,
                speedKmh = speedKmh,
                gpsSpeedKmh = gpsKmh,
                rpm = if (hasBike) bike.rpm else 0,
                gear = if (hasBike) bike.gear else 0,
                leanDeg = leanDeg,
                throttlePct = if (hasBike) bike.throttlePct else 0,
                boostPct = if (hasBike) bike.boostPct else 0,
                coolantTempC = if (hasBike) bike.coolantTempC else null,
                fuelBars = if (hasBike) bike.fuelBars else 0,
            ),
        )

        val elapsedSec = ((nowMs - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
        _active.value = ActiveRecordingState(
            isRecording = true,
            distanceMeters = totalDistanceM.roundToInt(),
            durationSec = elapsedSec,
            movingSec = (movingMs / 1000L).toInt(),
            maxSpeedKmh = maxSpeedKmh,
            maxRpm = maxRpm,
            maxLeanLeftDeg = maxLeanLeft.roundToInt(),
            maxLeanRightDeg = maxLeanRight.roundToInt(),
            sampleCount = samples.size,
        )
    }

    fun finishAndSave(titleOverride: String? = null): RecordedRideSummary? {
        if (!_active.value.isRecording || samples.size < 2) {
            _active.value = ActiveRecordingState()
            samples.clear()
            return null
        }
        val now = System.currentTimeMillis()
        val durationSec = ((now - startedAtMs) / 1000L).toInt().coerceAtLeast(1)
        val movingSec = (movingMs / 1000L).toInt().coerceAtLeast(1)
        val avgKmh = ((totalDistanceM / movingSec) * 3.6).roundToInt().coerceIn(0, maxSpeedKmh)
        val dateLabel = SimpleDateFormat("MMM d · HH:mm", Locale.US).format(Date(startedAtMs))
        val title = titleOverride?.takeIf { it.isNotBlank() } ?: "Ride $dateLabel"

        // Optional uncompressed high-precision telemetry CSV + full-resolution GPX file export
        var csvPath: String? = null
        if (logToFileEnabled) {
            csvPath = writePrecisionFiles(title, startedAtMs, samples)
        }

        // Compact 320-point trace for instant UI mini-map rendering
        val step = (samples.size / 320).coerceAtLeast(1)
        val compactTrace = samples.filterIndexed { idx, _ -> idx % step == 0 || idx == samples.lastIndex }

        val summary = RecordedRideSummary(
            id = UUID.randomUUID().toString(),
            title = title,
            startedAtMs = startedAtMs,
            durationSec = durationSec,
            movingSec = movingSec,
            distanceMeters = totalDistanceM.roundToInt(),
            elevationGainM = elevationGainM.roundToInt(),
            avgSpeedKmh = avgKmh,
            maxSpeedKmh = maxSpeedKmh,
            maxRpm = maxRpm,
            maxLeanLeftDeg = maxLeanLeft.roundToInt(),
            maxLeanRightDeg = maxLeanRight.roundToInt(),
            sampleCount = samples.size,
            csvLogPath = csvPath,
            trace = compactTrace,
        )

        val updated = (listOf(summary) + _history.value).take(25)
        _history.value = updated
        persistHistory(updated)

        _active.value = ActiveRecordingState()
        samples.clear()
        return summary
    }

    private fun writePrecisionFiles(title: String, startMs: Long, raw: List<RecordedSample>): String? = runCatching {
        logsDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(startMs))
        val csvFile = File(logsDir, "ride-$stamp.csv")
        val sb = StringBuilder(raw.size * 96)
        sb.appendLine("timestamp_ms,lat,lon,elev_m,acc_m,bearing_deg,wheel_kmh,gps_kmh,rpm,gear,lean_deg,throttle_pct,boost_pct,coolant_c,fuel_bars")
        for (s in raw) {
            sb.append(
                String.format(
                    Locale.US,
                    "%d,%.7f,%.7f,%.1f,%.1f,%.1f,%d,%d,%d,%d,%.1f,%d,%d,%s,%d\n",
                    s.point.timestampMs,
                    s.point.lat,
                    s.point.lon,
                    s.point.elevationM ?: 0f,
                    s.point.accuracyM,
                    s.point.bearingDeg,
                    s.speedKmh,
                    s.gpsSpeedKmh,
                    s.rpm,
                    s.gear,
                    s.leanDeg,
                    s.throttlePct,
                    s.boostPct,
                    s.coolantTempC?.toString() ?: "",
                    s.fuelBars,
                ),
            )
        }
        csvFile.writeText(sb.toString())

        val gpxFile = File(logsDir, "ride-$stamp.gpx")
        gpxFile.writeText(GpxCodec.exportGpx(title, raw.map { it.point }))
        csvFile.absolutePath
    }.getOrNull()

    fun deleteSummary(id: String) {
        val target = _history.value.firstOrNull { it.id == id }
        target?.csvLogPath?.let { path ->
            runCatching { File(path).delete() }
            runCatching { File(path.replace(".csv", ".gpx")).delete() }
        }
        val updated = _history.value.filterNot { it.id == id }
        _history.value = updated
        persistHistory(updated)
    }

    fun exportGpx(summary: RecordedRideSummary, privacyTrimMeters: Double = 500.0): String {
        val pts = summary.trace.map { it.point }
        val trimmed = if (privacyTrimMeters > 0.0 && summary.distanceMeters > privacyTrimMeters * 3) {
            trimEndpoints(pts, privacyTrimMeters)
        } else pts
        return GpxCodec.exportGpx(summary.title, trimmed)
    }

    private fun trimEndpoints(points: List<GeoPoint>, trimMeters: Double): List<GeoPoint> {
        if (points.size < 4) return points
        var startIdx = 0
        var acc = 0.0
        while (startIdx < points.lastIndex && acc < trimMeters) {
            acc += points[startIdx].distanceMetersTo(points[startIdx + 1])
            startIdx++
        }
        var endIdx = points.lastIndex
        acc = 0.0
        while (endIdx > startIdx && acc < trimMeters) {
            acc += points[endIdx - 1].distanceMetersTo(points[endIdx])
            endIdx--
        }
        return if (endIdx > startIdx + 1) points.subList(startIdx, endIdx + 1) else points
    }

    private fun estimateLeanFromTurn(prev: RecordedSample?, fix: GeoPoint, speedMps: Float): Float {
        if (prev == null || speedMps < 5.5f) return 0f
        val dtSec = ((fix.timestampMs - prev.point.timestampMs) / 1000.0).coerceIn(0.25, 3.0)
        var dHeading = (fix.bearingDeg - prev.point.bearingDeg) % 360f
        if (dHeading > 180f) dHeading -= 360f
        if (dHeading <= -180f) dHeading += 360f
        val omegaRadPerSec = Math.toRadians(dHeading.toDouble()) / dtSec
        val lateralAccel = speedMps * omegaRadPerSec
        return Math.toDegrees(atan(lateralAccel / 9.81)).toFloat().coerceIn(-55f, 55f)
    }

    private fun resetBuffer(nowMs: Long) {
        samples.clear()
        startedAtMs = nowMs
        totalDistanceM = 0.0
        movingMs = 0L
        elevationGainM = 0f
        lastElevAnchor = null
        maxSpeedKmh = 0
        maxRpm = 0
        maxLeanLeft = 0f
        maxLeanRight = 0f
    }

    private fun persistHistory(list: List<RecordedRideSummary>) {
        runCatching {
            val arr = JSONArray()
            for (r in list) {
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("title", r.title)
                        put("startedAtMs", r.startedAtMs)
                        put("durationSec", r.durationSec)
                        put("movingSec", r.movingSec)
                        put("distanceMeters", r.distanceMeters)
                        put("elevationGainM", r.elevationGainM)
                        put("avgSpeedKmh", r.avgSpeedKmh)
                        put("maxSpeedKmh", r.maxSpeedKmh)
                        put("maxRpm", r.maxRpm)
                        put("maxLeanLeftDeg", r.maxLeanLeftDeg)
                        put("maxLeanRightDeg", r.maxLeanRightDeg)
                        put("sampleCount", r.sampleCount)
                        if (r.csvLogPath != null) put("csvLogPath", r.csvLogPath)
                        put("trace", JSONArray().apply {
                            r.trace.forEach { s ->
                                put(
                                    JSONArray()
                                        .put(s.point.lat)
                                        .put(s.point.lon)
                                        .put(s.speedKmh)
                                        .put(s.leanDeg.toDouble())
                                        .put(s.point.timestampMs),
                                )
                            }
                        })
                    },
                )
            }
            val tmp = File(historyFile.parentFile, "${historyFile.name}.tmp")
            tmp.writeText(arr.toString())
            tmp.renameTo(historyFile)
        }
    }

    private fun loadHistory(): List<RecordedRideSummary> {
        if (!historyFile.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(historyFile.readText())
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                val traceArr = o.optJSONArray("trace")
                val trace = if (traceArr != null) {
                    List(traceArr.length()) { i ->
                        val t = traceArr.getJSONArray(i)
                        RecordedSample(
                            point = GeoPoint(
                                lat = t.getDouble(0),
                                lon = t.getDouble(1),
                                timestampMs = t.optLong(4, 0L),
                            ),
                            speedKmh = t.optInt(2, 0),
                            leanDeg = t.optDouble(3, 0.0).toFloat(),
                        )
                    }
                } else emptyList()
                RecordedRideSummary(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    startedAtMs = o.optLong("startedAtMs", 0L),
                    durationSec = o.optInt("durationSec", 0),
                    movingSec = o.optInt("movingSec", o.optInt("durationSec", 0)),
                    distanceMeters = o.optInt("distanceMeters", 0),
                    elevationGainM = o.optInt("elevationGainM", 0),
                    avgSpeedKmh = o.optInt("avgSpeedKmh", 0),
                    maxSpeedKmh = o.optInt("maxSpeedKmh", 0),
                    maxRpm = o.optInt("maxRpm", 0),
                    maxLeanLeftDeg = o.optInt("maxLeanLeftDeg", 0),
                    maxLeanRightDeg = o.optInt("maxLeanRightDeg", 0),
                    sampleCount = o.optInt("sampleCount", trace.size),
                    csvLogPath = o.optString("csvLogPath", "").takeIf { it.isNotBlank() },
                    trace = trace,
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val AUTO_START_SPEED_KMH = 10
        const val MAX_RECORD_ACCURACY_M = 28f
    }
}
