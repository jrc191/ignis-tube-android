@file:Suppress("unused", "UNUSED_PARAMETER")

package android.hardware

class Sensor { companion object { const val TYPE_ACCELEROMETER = 1; const val TYPE_GRAVITY = 9; const val TYPE_ROTATION_VECTOR = 11; const val TYPE_GAME_ROTATION_VECTOR = 15 } }
class SensorEvent(val values: FloatArray, val sensor: Sensor)
interface SensorEventListener { fun onSensorChanged(e: SensorEvent); fun onAccuracyChanged(s: Sensor?, p: Int) }
class SensorManager {
    fun getDefaultSensor(t: Int): Sensor? = null
    fun registerListener(l: SensorEventListener, s: Sensor?, p: Int) = false
    fun unregisterListener(l: SensorEventListener) {}
    companion object { const val SENSOR_DELAY_UI = 2; const val GRAVITY_EARTH = 9.80665f; const val SENSOR_DELAY_GAME = 1 }
}
