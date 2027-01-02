@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.hardware.camera2

import com.leo.arperso.Platform
import kotlin.math.PI
import kotlin.math.tan

class SizeF(val width: Float, val height: Float)

/** Capteur imaginaire de focale 1 mm qui a le champ de vision de la vraie caméra arrière. */
class CameraCharacteristics {
    class Key<T>(internal val read: () -> T)

    fun <T> get(key: Key<T>): T? = key.read()

    companion object {
        const val LENS_FACING_BACK = 1
        val LENS_FACING = Key { LENS_FACING_BACK }
        val LENS_INFO_AVAILABLE_FOCAL_LENGTHS = Key { floatArrayOf(1f) }
        val SENSOR_INFO_PHYSICAL_SIZE = Key {
            val long = (2 * tan(Platform.current.cameraVerticalFov() * PI / 360)).toFloat()
            SizeF(long, long * 0.75f)
        }
    }
}

object CameraManager {
    val cameraIdList = arrayOf("0")
    fun getCameraCharacteristics(id: String) = CameraCharacteristics()
}
