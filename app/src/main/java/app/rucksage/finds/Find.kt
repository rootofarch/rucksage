package app.rucksage.finds

import org.json.JSONArray
import org.json.JSONObject

/** Where a find was made. [accuracy] in metres, 0 if unknown. */
data class FindPlace(val lat: Double, val lon: Double, val accuracy: Float = 0f, val source: Source = Source.DEVICE) {
    enum class Source { PHOTO, DEVICE }
}

data class Candidate(val scientific: String, val probability: Float)

/** How sure the app was, as shown on the result screen. */
enum class Confidence { SURE, POSSIBLE, UNKNOWN }

/**
 * One saved find. Species are stored by scientific name only, so names, warnings and translations always
 * come from the current species list and never go stale.
 */
data class Find(
    val id: Long,
    /** When it was saved (ms since 1970) */
    val time: Long,
    /** File names in the photo folder, the first one is the main photo */
    val photos: List<String>,
    val confidence: Confidence,
    /** Best suggestions, most likely first */
    val candidates: List<Candidate>,
    /** Dangerous species that were also possible */
    val risks: List<String> = emptyList(),
    val place: FindPlace? = null,
    val note: String = "",
) {
    /** Empty if the app could not tell */
    val scientific: String get() = if (confidence == Confidence.UNKNOWN) "" else candidates.firstOrNull()?.scientific.orEmpty()
    val probability: Float get() = candidates.firstOrNull()?.probability ?: 0f

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("time", time)
        .put("photos", JSONArray(photos))
        .put("confidence", confidence.name)
        .put("candidates", JSONArray(candidates.map { JSONObject().put("name", it.scientific).put("p", it.probability.toDouble()) }))
        .put("risks", JSONArray(risks))
        .put("note", note)
        .apply {
            place?.let { put("place", JSONObject().put("lat", it.lat).put("lon", it.lon).put("accuracy", it.accuracy.toDouble()).put("source", it.source.name)) }
        }

    companion object {
        fun fromJson(o: JSONObject): Find = Find(
            id = o.getLong("id"),
            time = o.getLong("time"),
            photos = o.optJSONArray("photos").strings(),
            confidence = runCatching { Confidence.valueOf(o.getString("confidence")) }.getOrDefault(Confidence.UNKNOWN),
            candidates = o.optJSONArray("candidates")?.let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { Candidate(it.getString("name"), it.getDouble("p").toFloat()) } }
            }.orEmpty(),
            risks = o.optJSONArray("risks").strings(),
            note = o.optString("note"),
            place = o.optJSONObject("place")?.let { p ->
                FindPlace(
                    p.getDouble("lat"), p.getDouble("lon"), p.optDouble("accuracy", 0.0).toFloat(),
                    runCatching { FindPlace.Source.valueOf(p.getString("source")) }.getOrDefault(FindPlace.Source.DEVICE),
                )
            },
        )

        private fun JSONArray?.strings(): List<String> = this?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
    }
}
