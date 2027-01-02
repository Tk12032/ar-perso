@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.location

import com.leo.arperso.LocationSink
import com.leo.arperso.Platform
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class Location(val provider: String, val latitude: Double, val longitude: Double, val accuracy: Float) {
    companion object {
        fun distanceBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double, out: FloatArray) {
            fun rad(d: Double) = d * PI / 180
            val a = sin(rad(lat2 - lat1) / 2)
            val b = sin(rad(lon2 - lon1) / 2)
            val h = a * a + cos(rad(lat1)) * cos(rad(lat2)) * b * b
            out[0] = (2 * 6_371_008.8 * asin(sqrt(h.coerceIn(0.0, 1.0)))).toFloat()
        }
    }
}

fun interface LocationListener { fun onLocationChanged(location: Location) }

/** L'iPhone mélange lui-même GPS et réseau : un seul fournisseur. */
object LocationManager {
    const val GPS_PROVIDER = "gps"
    const val NETWORK_PROVIDER = "network"

    private val listeners = mutableListOf<LocationListener>()
    private var last: Location? = null

    fun isProviderEnabled(provider: String) = provider == GPS_PROVIDER
    fun getLastKnownLocation(provider: String) = last

    fun requestLocationUpdates(provider: String, minMs: Long, minM: Float, listener: LocationListener, looper: android.os.Looper) {
        listeners += listener
        if (listeners.size == 1) Platform.current.startLocation(object : LocationSink {
            override fun onLocation(lat: Double, lon: Double, accuracyM: Float) {
                val here = Location(GPS_PROVIDER, lat, lon, accuracyM)
                last = here
                listeners.toList().forEach { it.onLocationChanged(here) }
            }
        })
    }

    fun removeUpdates(listener: LocationListener) {
        if (listeners.remove(listener) && listeners.isEmpty()) Platform.current.stopLocation()
    }
}
