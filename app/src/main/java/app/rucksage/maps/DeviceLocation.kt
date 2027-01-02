package app.rucksage.maps

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.core.location.LocationManagerCompat

/**
 * Location directly from the phone (GPS and, if switched on, the phone's location service).
 * MapLibre's location engine used to deliver nothing on some phones – without an error message.
 * Here we get the location ourselves and pass it to the map.
 * The app does not send the location anywhere.
 */
class DeviceLocation(ctx: Context) {
    private val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var listener: LocationListener? = null

    fun isEnabled(): Boolean = try {
        LocationManagerCompat.isLocationEnabled(lm)
    } catch (e: Exception) {
        true
    }

    private fun providers(): List<String> {
        val all = try { lm.getProviders(true) } catch (e: Exception) { emptyList() }
        val wanted = mutableListOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT >= 31) wanted += LocationManager.FUSED_PROVIDER
        return wanted.filter { it in all }
    }

    /** Newest known location (can be minutes old), or null. */
    @SuppressLint("MissingPermission")
    fun lastKnown(): Location? {
        val list = (providers() + LocationManager.PASSIVE_PROVIDER).mapNotNull { p ->
            try { lm.getLastKnownLocation(p) } catch (e: Exception) { null }
        }
        return list.maxByOrNull { it.time }
    }

    /** Continuous updates; [onLocation] is called on the main thread. Only better or newer values. */
    @SuppressLint("MissingPermission")
    fun start(onLocation: (Location) -> Unit) {
        stop()
        var best: Location? = null
        val l = LocationListener { loc ->
            val b = best
            // Do not put less accurate network values over a fresh GPS value
            val take = b == null || loc.time - b.time > 10_000 || loc.accuracy <= b.accuracy + 5
            if (take) {
                best = loc
                onLocation(loc)
            }
        }
        listener = l
        for (p in providers()) {
            try {
                lm.requestLocationUpdates(p, 2000L, 0f, l, Looper.getMainLooper())
            } catch (e: Exception) {
                Log.w("DeviceLocation", "provider $p", e)
            }
        }
    }

    fun stop() {
        listener?.let { try { lm.removeUpdates(it) } catch (_: Exception) {} }
        listener = null
    }

    val running: Boolean get() = listener != null
}
