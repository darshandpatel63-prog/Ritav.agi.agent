package ai.ritav.agiagent.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.sqrt

/**
 * Real-time smoothed device motion telemetry from Android Accelerometer/Gravity & Gyroscope sensors.
 */
data class DeviceMotionState(
    val tiltX: Float = 0f,           // -1f (tilted left) .. +1f (tilted right)
    val tiltY: Float = 0f,           // -1f (tilted back) .. +1f (tilted forward)
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 9.81f,
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val shakeMagnitude: Float = 0f,  // excess G-force above 1G
    val lastShakeEventId: Long = 0L,
    val hasAccelerometer: Boolean = false,
    val hasGyroscope: Boolean = false,
    val isActive: Boolean = false
)

val LocalDeviceMotionState = compositionLocalOf { DeviceMotionState() }

/**
 * Lifecycle-aware hardware Accelerometer, Gravity, and Gyroscope gesture controller.
 * - Uses exponential low-pass smoothing at ~60Hz (SENSOR_DELAY_GAME) for silky 3D parallax & gravity-aware avatar eyes.
 * - Detects crisp Shake gestures (> 1.35G excess acceleration) with 1.1s debounce.
 * - Zero dangerous permissions required; safely degrades on emulators/devices lacking hardware sensors.
 */
class MotionGestureController(context: Context) : SensorEventListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _motionState = MutableStateFlow(
        DeviceMotionState(
            hasAccelerometer = gravitySensor != null || accelSensor != null,
            hasGyroscope = gyroSensor != null
        )
    )
    val motionState: StateFlow<DeviceMotionState> = _motionState.asStateFlow()

    private var sensitivity: Float = 1.0f
    private var smoothTiltX: Float = 0f
    private var smoothTiltY: Float = 0f
    private var lastShakeTimeMs: Long = 0L
    private var isRegistered: Boolean = false

    fun start(sensitivityMultiplier: Float = 1.0f) {
        sensitivity = sensitivityMultiplier.coerceIn(0.3f, 2.0f)
        if (isRegistered) return
        val sm = sensorManager ?: return
        var anyBound = false
        (gravitySensor ?: accelSensor)?.let { sensor ->
            sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
            anyBound = true
        }
        // If gravity sensor is used for smooth tilt, also register raw accelerometer for shake spikes
        if (gravitySensor != null && accelSensor != null) {
            sm.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroSensor?.let { sensor ->
            sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
            anyBound = true
        }
        isRegistered = anyBound
        _motionState.update { it.copy(isActive = anyBound) }
    }

    fun updateSensitivity(sensitivityMultiplier: Float) {
        sensitivity = sensitivityMultiplier.coerceIn(0.3f, 2.0f)
    }

    fun stop() {
        if (!isRegistered) return
        sensorManager?.unregisterListener(this)
        isRegistered = false
        smoothTiltX = 0f
        smoothTiltY = 0f
        _motionState.update {
            it.copy(
                tiltX = 0f,
                tiltY = 0f,
                gyroX = 0f,
                gyroY = 0f,
                gyroZ = 0f,
                shakeMagnitude = 0f,
                isActive = false
            )
        }
    }

    /**
     * Explicit gesture test helper used only inside the Avatar Studio Playground so users on
     * emulators without physical hardware movement can preview tilt/shake reactions.
     */
    fun triggerTestShake() {
        val now = System.currentTimeMillis()
        lastShakeTimeMs = now
        _motionState.update {
            it.copy(
                shakeMagnitude = 1.85f,
                lastShakeEventId = it.lastShakeEventId + 1L
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val alpha = 0.16f
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                val rawX = (-event.values[0] / 9.81f) * sensitivity
                val rawY = ((event.values[1] - 4.2f) / 9.81f) * sensitivity
                smoothTiltX += alpha * (rawX.coerceIn(-1f, 1f) - smoothTiltX)
                smoothTiltY += alpha * (rawY.coerceIn(-1f, 1f) - smoothTiltY)
                _motionState.update {
                    it.copy(
                        tiltX = smoothTiltX,
                        tiltY = smoothTiltY,
                        accelX = event.values[0],
                        accelY = event.values[1],
                        accelZ = event.values[2]
                    )
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val gForce = sqrt((ax * ax + ay * ay + az * az).toDouble()).toFloat() / SensorManager.GRAVITY_EARTH
                val excessG = kotlin.math.abs(gForce - 1f)

                val now = System.currentTimeMillis()
                val shakeThreshold = (1.38f / sensitivity.coerceAtLeast(0.6f)).coerceIn(0.85f, 2.2f)
                val shook = excessG > shakeThreshold && (now - lastShakeTimeMs) > 1_100L
                if (shook) lastShakeTimeMs = now

                if (gravitySensor == null) {
                    val rawX = (-ax / 9.81f) * sensitivity
                    val rawY = ((ay - 4.2f) / 9.81f) * sensitivity
                    smoothTiltX += alpha * (rawX.coerceIn(-1f, 1f) - smoothTiltX)
                    smoothTiltY += alpha * (rawY.coerceIn(-1f, 1f) - smoothTiltY)
                }

                _motionState.update { prev ->
                    prev.copy(
                        tiltX = smoothTiltX,
                        tiltY = smoothTiltY,
                        accelX = ax,
                        accelY = ay,
                        accelZ = az,
                        shakeMagnitude = excessG,
                        lastShakeEventId = if (shook) prev.lastShakeEventId + 1L else prev.lastShakeEventId
                    )
                }
            }

            Sensor.TYPE_GYROSCOPE -> {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                _motionState.update { prev ->
                    // Blend gentle gyro angular velocity into tilt responsiveness
                    val blendedX = (prev.tiltX + gy * 0.03f * sensitivity).coerceIn(-1f, 1f)
                    val blendedY = (prev.tiltY + gx * 0.03f * sensitivity).coerceIn(-1f, 1f)
                    prev.copy(
                        tiltX = blendedX,
                        tiltY = blendedY,
                        gyroX = gx,
                        gyroY = gy,
                        gyroZ = gz
                    )
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
