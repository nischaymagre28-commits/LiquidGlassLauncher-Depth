package com.liquidglass.launcher.depth

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Low-pass filtered gyroscope/accelerometer tilt controller driving real-time
 * multi-layer depth parallax across wallpaper, depth clock, foreground cutouts, and floating icons.
 */
class DepthSensorController(
    context: Context,
    private val onTiltChanged: (tx: Float, ty: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var smoothX = 0f
    private var smoothY = 0f
    private var baseX: Float? = null
    private var baseY: Float? = null
    private var running = false

    fun start() {
        if (running || gravitySensor == null || sensorManager == null) return
        running = true
        baseX = null
        baseY = null
        try {
            sensorManager.registerListener(this, gravitySensor, SensorManager.SENSOR_DELAY_GAME)
        } catch (_: Throwable) {
            running = false
        }
    }

    fun stop() {
        if (!running) return
        running = false
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Throwable) {}
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val g = sqrt(x * x + y * y + z * z).coerceAtLeast(0.001f)
        val nx = (x / g).coerceIn(-1f, 1f)
        val ny = atan2(y, z) / (Math.PI.toFloat() * 0.5f)

        if (baseX == null) {
            baseX = nx
            baseY = ny
        }
        // Gently recenter baseline over time so holding phone at any angle stays balanced
        baseX = baseX!! + (nx - baseX!!) * 0.0035f
        baseY = baseY!! + (ny - baseY!!) * 0.0035f

        val targetX = ((nx - baseX!!) * 2.2f).coerceIn(-1f, 1f)
        val targetY = ((ny - baseY!!) * 2.2f).coerceIn(-1f, 1f)

        smoothX += (targetX - smoothX) * 0.14f
        smoothY += (targetY - smoothY) * 0.14f
        onTiltChanged(smoothX, smoothY)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
