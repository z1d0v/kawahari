package io.github.z1d0v.kawahari.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Reference-counted fused hardware compass (TYPE_ROTATION_VECTOR with geomagnetic fallback)
 * for smooth 60 FPS viewing-cone orientation while browsing the map or walking on foot.
 * Motorcycle riding relies purely on GNSS course-over-ground to ignore bike steel/stator fields.
 */
class CompassHeadingSource(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

    private val activeClients = AtomicInteger(0)
    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var smoothedDeg: Float? = null
    private var lastEmittedDeg: Float? = null

    private val _azimuthDeg = MutableStateFlow<Float?>(null)
    val azimuthDeg: StateFlow<Float?> = _azimuthDeg

    fun acquire() {
        val s = sensor ?: return
        if (activeClients.getAndIncrement() == 0) {
            sensorManager?.registerListener(this, s, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun release() {
        val remaining = activeClients.decrementAndGet().coerceAtLeast(0)
        if (remaining == 0) {
            activeClients.set(0)
            sensorManager?.unregisterListener(this)
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientation)
        val rawDeg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()

        val prev = smoothedDeg
        val next = if (prev == null) {
            rawDeg
        } else {
            val delta = ((rawDeg - prev + 540f) % 360f) - 180f
            ((prev + delta * 0.22f) + 360f) % 360f
        }
        smoothedDeg = next

        val emitted = lastEmittedDeg
        val diff = if (emitted == null) 360f else abs(((next - emitted + 540f) % 360f) - 180f)
        if (diff >= 1.5f) {
            lastEmittedDeg = next
            _azimuthDeg.value = next
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
