package app.rucksage.finds

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.util.Log
import androidx.core.content.ContextCompat
import app.rucksage.maps.DeviceLocation
import app.rucksage.nature.Identification
import app.rucksage.nature.Ranking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saves the current result as a find, with the place.
 * A photo that carries its own position keeps it. For a photo taken just now the phone's position is used.
 * For an older photo from the gallery without a position the place stays empty: where the phone is now says
 * nothing about where the photo was taken.
 */
class FindRecorder(private val ctx: Context, private val scope: CoroutineScope, val store: FindStore) {
    private val device = DeviceLocation(ctx)
    private var locating: Job? = null
    private val _searching = MutableStateFlow<Long?>(null)

    /** Id of the find whose position is being measured */
    val searching: StateFlow<Long?> = _searching

    fun hasPermission() =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun needsDeviceLocation(id: Identification) = id.latLon == null && id.fromCamera

    suspend fun save(id: Identification): Find {
        val r = requireNotNull(id.ranking)
        val now = System.currentTimeMillis()
        val find = withContext(Dispatchers.IO) {
            store.add(listOf(id.photo) + id.more, now) { key, names -> of(r, id.latLon, key, now, names) }
        }
        if (needsDeviceLocation(id)) locate(find.id)
        return find
    }

    /** Takes the last known position if it is fresh, then keeps measuring for a while to improve it. */
    fun locate(findId: Long) {
        if (!hasPermission()) return
        locating?.cancel()
        device.stop()
        device.lastKnown()?.takeIf { System.currentTimeMillis() - it.time < FRESH_MS }?.let { put(findId, it) }
        _searching.value = findId
        locating = scope.launch {
            try {
                var good = false
                withContext(Dispatchers.Main) { device.start { loc -> put(findId, loc); if (loc.accuracy in 0.1f..GOOD_METRES) good = true } }
                val end = System.currentTimeMillis() + MEASURE_MS
                while (!good && System.currentTimeMillis() < end) delay(500)
            } catch (e: SecurityException) {
                Log.w("FindRecorder", "location", e)
            } finally {
                device.stop()
                if (_searching.value == findId) _searching.value = null
            }
        }
    }

    private fun put(findId: Long, loc: Location) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                store.update(findId) { f ->
                    val old = f.place
                    if (old == null || old.accuracy <= 0f || loc.accuracy < old.accuracy) f.copy(place = FindPlace(loc.latitude, loc.longitude, loc.accuracy)) else f
                }
            }
                .onFailure { Log.w("FindRecorder", "save", it) }
        }
    }

    companion object {
        private const val FRESH_MS = 2 * 60_000L
        private const val MEASURE_MS = 60_000L
        private const val GOOD_METRES = 15f
        private const val MAX_CANDIDATES = 5

        fun of(r: Ranking, latLon: DoubleArray?, id: Long, time: Long, photos: List<String>) = Find(
            id = id,
            time = time,
            photos = photos,
            confidence = when (r.level) {
                Ranking.Level.SURE -> Confidence.SURE
                Ranking.Level.POSSIBLE -> Confidence.POSSIBLE
                Ranking.Level.UNKNOWN -> Confidence.UNKNOWN
            },
            candidates = r.hits.take(MAX_CANDIDATES).map { Candidate(it.species.scientific, it.probability) },
            risks = r.risks.map { it.species.scientific },
            place = latLon?.let { FindPlace(it[0], it[1], source = FindPlace.Source.PHOTO) },
        )
    }
}
