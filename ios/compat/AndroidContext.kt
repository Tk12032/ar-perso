@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.content

import android.hardware.SensorManager
import android.location.LocationManager
import android.os.Vibrator
import android.os.VibratorManager
import com.leo.arperso.Platform
import com.leo.arperso.PrefStore

/** Le strict nécessaire de `android.content.Context` pour le code du jeu. */
open class Context {
    val packageName = "be.leomangez.foundfootage"

    fun getSharedPreferences(name: String, mode: Int) = SharedPreferences(name)

    fun getSystemService(name: String): Any? = when (name) {
        SENSOR_SERVICE -> SensorManager
        LOCATION_SERVICE -> LocationManager
        VIBRATOR_SERVICE -> Vibrator
        VIBRATOR_MANAGER_SERVICE -> VibratorManager
        CAMERA_SERVICE -> android.hardware.camera2.CameraManager
        else -> null
    }

    /** Seul usage dans le jeu : ouvrir les réglages de l'application. */
    fun startActivity(intent: Intent) {
        if (intent.action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) Platform.current.openSettings()
    }

    companion object {
        const val MODE_PRIVATE = 0
        const val SENSOR_SERVICE = "sensor"
        const val LOCATION_SERVICE = "location"
        const val VIBRATOR_SERVICE = "vibrator"
        const val VIBRATOR_MANAGER_SERVICE = "vibrator_manager"
        const val CAMERA_SERVICE = "camera"
    }
}

class Intent(val action: String, val data: android.net.Uri? = null)

/** Chaque valeur est rangée sous « fichier.clé ». */
class SharedPreferences(private val file: String) {
    private fun k(key: String) = "$file.$key"
    fun getString(key: String, def: String?): String? = PrefStore.getString(k(key)) ?: def
    fun getBoolean(key: String, def: Boolean) = if (PrefStore.has(k(key))) PrefStore.getBoolean(k(key)) else def
    fun getInt(key: String, def: Int) = if (PrefStore.has(k(key))) PrefStore.getInt(k(key)) else def
    fun getFloat(key: String, def: Float) = if (PrefStore.has(k(key))) PrefStore.getFloat(k(key)) else def
    fun edit() = Editor()

    inner class Editor {
        private val todo = mutableListOf<() -> Unit>()
        private fun set(key: String, value: Any?) = apply { todo += { PrefStore.set(k(key), value) } }
        fun putString(key: String, v: String?) = set(key, v)
        fun putBoolean(key: String, v: Boolean) = set(key, v)
        fun putInt(key: String, v: Int) = set(key, v)
        fun putFloat(key: String, v: Float) = set(key, v)
        fun remove(key: String) = set(key, null)
        fun clear() = apply { todo.add(0) { PrefStore.clear("$file.") } }
        fun apply() { todo.forEach { it() }; todo.clear() }
        fun commit(): Boolean { apply(); return true }
    }
}
