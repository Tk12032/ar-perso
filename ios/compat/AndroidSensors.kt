@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.hardware

import com.leo.arperso.MotionSink
import com.leo.arperso.Platform
import kotlin.math.cos
import kotlin.math.sin

class Sensor internal constructor(val type: Int) {
    companion object {
        const val TYPE_LINEAR_ACCELERATION = 10
        const val TYPE_ROTATION_VECTOR = 11
        const val TYPE_GAME_ROTATION_VECTOR = 15
        const val TYPE_STEP_DETECTOR = 18
    }
}

class SensorEvent(val sensor: Sensor, val values: FloatArray)

interface SensorEventListener {
    fun onSensorChanged(event: SensorEvent)
    fun onAccuracyChanged(sensor: Sensor?, accuracy: Int)
}

/** Angle mesuré par le téléphone plutôt que tiré d'un modèle du champ magnétique. */
class GeomagneticField(lat: Float, lon: Float, altitude: Float, time: Long) {
    val declination = Platform.current.declination().toFloat()
}

/**
 * Capteurs de mouvement. Le podomètre de l'iPhone rend ses pas par paquets, plusieurs secondes après : il n'est pas
 * proposé, et le jeu compte alors les pas avec l'accéléromètre, comme sur un Android sans podomètre.
 */
object SensorManager : MotionSink {
    const val SENSOR_DELAY_FASTEST = 0
    const val SENSOR_DELAY_GAME = 1
    const val SENSOR_DELAY_UI = 2

    private class Entry(val listener: SensorEventListener, val sensor: Sensor, val every: Int)

    private val entries = mutableListOf<Entry>()
    private val sensors = listOf(Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR)
        .associateWith { Sensor(it) }
    private var tick = 0

    fun getDefaultSensor(type: Int): Sensor? = sensors[type]

    fun registerListener(listener: SensorEventListener, sensor: Sensor, delay: Int): Boolean {
        // 100 mesures par seconde : l'image les prend toutes, les pas une sur deux, la boussole une sur six.
        val every = when {
            delay == SENSOR_DELAY_UI -> 6
            sensor.type == Sensor.TYPE_LINEAR_ACCELERATION -> 2
            else -> 1
        }
        entries += Entry(listener, sensor, every)
        if (entries.size == 1) Platform.current.startMotion(this)
        return true
    }

    fun unregisterListener(listener: SensorEventListener) {
        if (entries.removeAll { it.listener === listener } && entries.isEmpty()) Platform.current.stopMotion()
    }

    /** Ici, le « vecteur » est déjà la matrice. */
    fun getRotationMatrixFromVector(r: FloatArray, vector: FloatArray) { vector.copyInto(r) }

    override fun onMotion(
        m0: Float, m1: Float, m2: Float, m3: Float, m4: Float, m5: Float, m6: Float, m7: Float, m8: Float,
        northOffset: Float, ax: Float, ay: Float, az: Float,
    ) {
        tick++
        for (e in entries.toList()) {
            if (tick % e.every != 0) continue
            val values = when (e.sensor.type) {
                Sensor.TYPE_LINEAR_ACCELERATION -> floatArrayOf(ax, ay, az)
                Sensor.TYPE_GAME_ROTATION_VECTOR -> floatArrayOf(m0, m1, m2, m3, m4, m5, m6, m7, m8)
                else -> {
                    if (northOffset.isNaN()) continue
                    val c = cos(northOffset)
                    val s = sin(northOffset)
                    floatArrayOf(
                        c * m0 - s * m3, c * m1 - s * m4, c * m2 - s * m5,
                        s * m0 + c * m3, s * m1 + c * m4, s * m2 + c * m5,
                        m6, m7, m8,
                    )
                }
            }
            e.listener.onSensorChanged(SensorEvent(e.sensor, values))
        }
    }
}
