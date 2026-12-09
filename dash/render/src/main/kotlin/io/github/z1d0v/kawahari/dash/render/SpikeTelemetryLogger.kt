package io.github.z1d0v.kawahari.dash.render

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import io.github.z1d0v.kawahari.core.model.FrameMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileWriter
import java.util.Locale

data class SpikeSample(
    val running: Boolean = false,
    val elapsedSec: Long = 0L,
    val screenInteractive: Boolean = true,
    val batteryPct: Int = -1,
    val batteryTempC: Float = 0f,
    val logFilePath: String? = null,
)

/**
 * Phase 0.5 Spike A logger: samples battery %, thermal temperature, screen lock state,
 * MapLibre render latency, and JPEG throughput every 5 s to CSV for 30-min pocket soak tests.
 */
class SpikeTelemetryLogger(
    private val context: Context,
    private val metricsProvider: () -> FrameMetrics,
    private val mapStatsProvider: () -> MapBackendStats,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _sample = MutableStateFlow(SpikeSample())
    val sample: StateFlow<SpikeSample> = _sample

    fun start(sampleIntervalMs: Long = 5_000L) {
        stop()
        val dir = File(context.filesDir, "spike-logs").apply { mkdirs() }
        val file = File(dir, "spike-${System.currentTimeMillis()}.csv")
        val startMs = System.currentTimeMillis()

        job = scope.launch {
            FileWriter(file, false).use { writer ->
                writer.write(
                    "elapsed_s,backend,screen_on,battery_pct,battery_temp_c,dash_fps,map_fps,map_ms,render_ms,jpeg_ms,jpeg_kb\n",
                )
                writer.flush()

                while (isActive) {
                    val elapsedSec = (System.currentTimeMillis() - startMs) / 1000L
                    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    val screenOn = pm.isInteractive

                    val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                    val scale = battIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                    val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
                    val tempTenths = battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
                    val tempC = tempTenths / 10f

                    val m = metricsProvider()
                    val ms = mapStatsProvider()

                    writer.write(
                        String.format(
                            Locale.US,
                            "%d,%s,%s,%d,%.1f,%.1f,%.1f,%.2f,%.2f,%.2f,%.1f\n",
                            elapsedSec,
                            ms.backend.name,
                            screenOn,
                            pct,
                            tempC,
                            m.fps,
                            ms.mapFps,
                            ms.mapRenderMs,
                            m.renderMs,
                            m.encodeMs,
                            m.jpegBytes / 1024f,
                        ),
                    )
                    writer.flush()

                    _sample.value = SpikeSample(
                        running = true,
                        elapsedSec = elapsedSec,
                        screenInteractive = screenOn,
                        batteryPct = pct,
                        batteryTempC = tempC,
                        logFilePath = file.absolutePath,
                    )
                    delay(sampleIntervalMs)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _sample.value = _sample.value.copy(running = false)
    }
}
