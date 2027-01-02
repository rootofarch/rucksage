package app.rucksage.places

import android.content.Context
import android.util.JsonReader
import android.util.Log
import app.rucksage.core.NetState
import app.rucksage.core.tr
import app.rucksage.maps.RegionDef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Kinds of emergency places on the map. [code] is in the map data. */
enum class PlaceKind(val code: String, val minZoom: Float, val color: Int, private val en: String) {
    HOSPITAL("h", 6f, 0xFFD32F2F.toInt(), "Hospital"),
    HELP("n", 8f, 0xFF1565C0.toInt(), "Emergency meeting point"),
    SHELTER("s", 8f, 0xFFF57C00.toInt(), "Shelter"),
    PHARMACY("p", 10f, 0xFF2E7D32.toInt(), "Pharmacy"),
    CHEMIST("c", 11f, 0xFF00897B.toInt(), "Drugstore"),
    DOCTOR("d", 11f, 0xFF7B1FA2.toInt(), "Doctor"),
    AED("a", 12f, 0xFF00A651.toInt(), "Defibrillator (AED)"),
    RESCUE("r", 9f, 0xFF283593.toInt(), "Ambulance, fire, police"),
    BUNKER("b", 10f, 0xFF616161.toInt(), "Bunker");

    val label: String get() = tr(en)

    companion object {
        fun of(code: String) = entries.firstOrNull { it.code == code }

        /** Loaded since Rucksack 0.10.0; countries stored earlier do not have them yet */
        val SINCE_V2 = setOf(DOCTOR, AED, RESCUE)
    }
}

data class Place(
    val kind: PlaceKind,
    val lat: Double,
    val lon: Double,
    val name: String,
    /** Address, opening hours etc., one per line (as one text, saves memory with many places) */
    val info: String,
) {
    val details: List<String> get() = if (info.isEmpty()) emptyList() else info.split('\n')
}

/** A loaded country. [format] 1 = before Rucksack 0.10.0 (without doctors, defibrillators, rescue) */
data class PlaceSet(
    val id: String,
    val name: String,
    val date: Long,
    val places: List<Place>,
    val format: Int = PlaceParser.FORMAT,
    /** Loaded only partly (some areas failed because the servers were overloaded) */
    val partial: Boolean = false,
)

/**
 * Emergency places from OpenStreetMap: hospitals, pharmacies, drugstores, shelters, bunkers, meeting points.
 * Loaded once per country through the Overpass API (only on request, like the maps) and then stored offline.
 */
object PlaceParser {
    /** Version of the storage format and of the kinds loaded */
    const val FORMAT = 2

    private val SHELTER_BUNKERS = setOf("bomb_shelter", "air_raid_shelter", "nuclear")
    private val RESCUE_AMENITIES = setOf("fire_station", "police")
    private val DOCTOR_AMENITIES = setOf("doctors", "clinic")
    private val DOCTOR_HEALTHCARE = setOf("doctor", "clinic", "centre")

    fun kindOf(t: Map<String, String>): PlaceKind? = when {
        t["amenity"] == "hospital" || t["healthcare"] == "hospital" -> PlaceKind.HOSPITAL
        t["emergency"] == "disaster_help_point" -> PlaceKind.HELP
        t["amenity"] == "pharmacy" -> PlaceKind.PHARMACY
        t["shop"] == "chemist" -> PlaceKind.CHEMIST
        t["shelter_type"] == "bomb_shelter" || t["bunker_type"] in SHELTER_BUNKERS -> PlaceKind.SHELTER
        t["military"] == "bunker" || t["building"] == "bunker" -> PlaceKind.BUNKER
        t["emergency"] == "defibrillator" -> PlaceKind.AED
        t["emergency"] == "ambulance_station" || t["amenity"] in RESCUE_AMENITIES -> PlaceKind.RESCUE
        t["amenity"] in DOCTOR_AMENITIES || t["healthcare"] in DOCTOR_HEALTHCARE -> PlaceKind.DOCTOR
        else -> null
    }

    /** Details for the info card. Phone numbers are only text – the app never calls by itself. */
    fun details(kind: PlaceKind, t: Map<String, String>): List<String> {
        val out = mutableListOf<String>()
        fun a(k: String) = t["addr:$k"] ?: t["contact:$k"]
        val street = listOfNotNull(a("street") ?: a("place"), a("housenumber")).joinToString(" ")
        val city = listOfNotNull(a("postcode"), a("city")).joinToString(" ")
        val addr = listOf(street, city).filter { it.isNotBlank() }.joinToString(", ")
        if (addr.isNotBlank()) out += addr
        if (kind == PlaceKind.HOSPITAL) {
            when (t["emergency"]) {
                "yes" -> out += tr("With emergency department")
                "no" -> out += tr("No emergency department")
            }
        }
        if (kind == PlaceKind.BUNKER || kind == PlaceKind.SHELTER) {
            val closed = t["abandoned"] == "yes" || t["disused"] == "yes" || t.keys.any { it.startsWith("disused:") || it.startsWith("abandoned:") }
            if (closed) out += tr("Disused or abandoned")
            else if (t["historic"] != null || t["historic:military"] != null) out += tr("Historic site")
            if (kind == PlaceKind.BUNKER) out += tr("Mostly military, often not publicly accessible")
            t["access"]?.let { if (it == "private" || it == "no") out += tr("No public access") }
        }
        if (kind == PlaceKind.RESCUE) {
            when {
                t["emergency"] == "ambulance_station" -> out += tr("Ambulance station")
                t["amenity"] == "fire_station" -> out += tr("Fire station")
                t["amenity"] == "police" -> out += tr("Police")
            }
        }
        if (kind == PlaceKind.AED) {
            (t["defibrillator:location"] ?: t["defibrillator:location:${app.rucksage.core.Lang.code}"] ?: t["description"])
                ?.takeIf { it.length < 200 }?.let { out += tr("Location: ") + it }
            if (t["indoor"] == "yes") out += tr("Indoors")
            t["access"]?.let { if (it == "private" || it == "no" || it == "customers") out += tr("No public access") }
        }
        if (kind == PlaceKind.HELP && t["description"] != null) out += t["description"]!!
        t["opening_hours"]?.let { out += tr("Opening hours: ") + it }
        t["operator"]?.let { if (it.length < 80) out += tr("Operator: ") + it }
        (t["phone"] ?: t["contact:phone"])?.let { out += tr("Phone ") + it }
        return out
    }

    fun nameOf(kind: PlaceKind, t: Map<String, String>): String =
        (t["name:${app.rucksage.core.Lang.code}"] ?: t["name"] ?: t["short_name"]
            // for defibrillators the description mostly says when they are available, not a name
            ?: t["description"]?.takeIf { it.length < 60 && kind != PlaceKind.AED } ?: "").trim()

    /** Reads the answer of the Overpass API (JSON) element by element, without keeping everything in memory. */
    fun parseOverpass(input: InputStream, onElement: (Place) -> Unit) = parseOverpass(input) { _, p -> onElement(p) }

    /** As above, with the OSM key (e.g. «way/123») to remove duplicates from several parts. */
    fun parseOverpass(input: InputStream, onElement: (String, Place) -> Unit) {
        JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                val key = r.nextName()
                // An abort on the server (time/memory) is a «remark» in the JSON – places are then missing
                if (key == "remark") {
                    val remark = r.nextString()
                    if (remark.contains("error", ignoreCase = true)) throw java.io.IOException("Overpass: " + remark.take(120))
                    continue
                }
                if (key != "elements") {
                    r.skipValue()
                    continue
                }
                r.beginArray()
                while (r.hasNext()) {
                    var lat = Double.NaN
                    var lon = Double.NaN
                    var type = ""
                    var id = ""
                    val tags = HashMap<String, String>()
                    r.beginObject()
                    while (r.hasNext()) {
                        when (r.nextName()) {
                            "lat" -> lat = r.nextDouble()
                            "lon" -> lon = r.nextDouble()
                            "type" -> type = r.nextString()
                            "id" -> id = r.nextString()
                            "center" -> {
                                r.beginObject()
                                while (r.hasNext()) when (r.nextName()) {
                                    "lat" -> lat = r.nextDouble()
                                    "lon" -> lon = r.nextDouble()
                                    else -> r.skipValue()
                                }
                                r.endObject()
                            }
                            "tags" -> {
                                r.beginObject()
                                while (r.hasNext()) {
                                    val k = r.nextName()
                                    tags[k] = r.nextString()
                                }
                                r.endObject()
                            }
                            else -> r.skipValue()
                        }
                    }
                    r.endObject()
                    if (lat.isNaN() || lon.isNaN()) continue
                    val kind = kindOf(tags) ?: continue
                    onElement("$type/$id", Place(kind, lat, lon, nameOf(kind, tags), details(kind, tags).joinToString("\n")))
                }
                r.endArray()
            }
            r.endObject()
        }
    }

    /**
     * Split larger countries into parts, otherwise the server aborts: medium ones (Germany, France …)
     * in 5°-Felder, sehr grosse (USA, Russland, Brasilien …) in 10°-Felder.
     * Only parts that touch the country. Small countries: a single query (null).
     */
    fun tiles(r: RegionDef): List<DoubleArray>? {
        val a = r.area
        val w = a.maxLon - a.minLon
        val h = a.maxLat - a.minLat
        if (w * h <= 4.0) return null
        // small (Switzerland, Austria): 1°, medium (Germany, France): 2°, large: 4°; if a square fails it is split
        val step = when {
            w * h <= 30.0 -> 1.0
            w * h <= 600.0 -> 2.0
            else -> 4.0
        }
        val out = mutableListOf<DoubleArray>()
        var lat = Math.floor(a.minLat / step) * step
        while (lat < a.maxLat) {
            var lon = Math.floor(a.minLon / step) * step
            while (lon < a.maxLon) {
                val s = lat
                val n = lat + step
                val west = lon
                val e = lon + step
                val touches = a.polygons.any { p -> (p.indices step 2).any { i -> p[i] in west..e && p[i + 1] in s..n } } ||
                    a.contains((west + e) / 2, (s + n) / 2)
                if (touches) out += doubleArrayOf(s, west, n, e)
                lon += step
            }
            lat += step
        }
        return out
    }

    /**
     * Query for a rectangle [south, west, north, east]. Only rectangles (no «area»): much easier for the often
     * overloaded public servers; places outside the country are sorted out in the app afterwards.
     */
    fun query(r: RegionDef, tile: DoubleArray? = null, timeout: Int = 120): String {
        val a = r.area
        val t = tile ?: doubleArrayOf(a.minLat, a.minLon, a.maxLat, a.maxLon)
        val box = String.format(java.util.Locale.ROOT, "(%.4f,%.4f,%.4f,%.4f)", t[0], t[1], t[2], t[3])
        val filters = listOf(
            "nwr[\"amenity\"~\"^(hospital|pharmacy|doctors|clinic|fire_station|police)$\"]",
            "nwr[\"healthcare\"~\"^(hospital|doctor|clinic|centre)$\"]",
            "nwr[\"shop\"=\"chemist\"]",
            "nwr[\"emergency\"~\"^(disaster_help_point|defibrillator|ambulance_station)$\"]",
            "nwr[\"shelter_type\"=\"bomb_shelter\"]",
            "nwr[\"bunker_type\"~\"^(bomb_shelter|air_raid_shelter|nuclear)$\"]",
            "nwr[\"military\"=\"bunker\"]",
            "nwr[\"building\"=\"bunker\"]",
        )
        return "[out:json][timeout:$timeout];(" + filters.joinToString("") { "$it$box;" } + ");out center tags;"
    }

    /** Is the place in the country? With about 3 km of tolerance because the borders are simplified. */
    fun inRegion(r: RegionDef, lat: Double, lon: Double): Boolean {
        val a = r.area
        if (a.contains(lon, lat)) return true
        val m = 0.03
        if (lon < a.minLon - m || lon > a.maxLon + m || lat < a.minLat - m || lat > a.maxLat + m) return false
        return listOf(-m to 0.0, m to 0.0, 0.0 to -m, 0.0 to m, -m to -m, m to m, -m to m, m to -m).any { (dx, dy) -> a.contains(lon + dx, lat + dy) }
    }

    private fun jsonString(s: String): String {
        val sb = StringBuilder(s.length + 2).append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c < ' ' -> sb.append(String.format("\\u%04x", c.code))
            else -> sb.append(c)
        }
        return sb.append('"').toString()
    }

    /** All places as GeoJSON for the map (name, kind, key for looking them up) */
    fun writeGeoJson(sets: List<PlaceSet>, out: java.io.Writer) {
        out.write("{\"type\":\"FeatureCollection\",\"features\":[")
        var first = true
        for (s in sets) {
            s.places.forEachIndexed { i, p ->
                if (!first) out.write(",")
                first = false
                out.write("{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
                out.write(String.format(java.util.Locale.ROOT, "%.6f,%.6f", p.lon, p.lat))
                out.write("]},\"properties\":{\"k\":\"${p.kind.code}\",\"n\":")
                out.write(jsonString(p.name))
                out.write(",\"id\":")
                out.write(jsonString("${s.id}:$i"))
                out.write("}}")
            }
        }
        out.write("]}")
    }

    // Eigenes, kompaktes Speicherformat
    fun toJson(set: PlaceSet): String {
        val arr = JSONArray()
        for (p in set.places) {
            arr.put(JSONArray().put(p.kind.code).put(p.lat).put(p.lon).put(p.name).put(p.info))
        }
        return JSONObject().put("id", set.id).put("name", set.name).put("date", set.date).put("v", set.format).put("partial", set.partial)
            .put("places", arr).toString()
    }

    fun fromJson(s: String): PlaceSet {
        val o = JSONObject(s)
        val arr = o.getJSONArray("places")
        val list = ArrayList<Place>(arr.length())
        for (i in 0 until arr.length()) {
            val a = arr.getJSONArray(i)
            val kind = PlaceKind.of(a.getString(0)) ?: continue
            // Format 0.7.0: list; later: one text
            val info = a.optJSONArray(4)?.let { d -> List(d.length()) { d.getString(it) }.joinToString("\n") } ?: a.optString(4)
            list += Place(kind, a.getDouble(1), a.getDouble(2), a.getString(3), info)
        }
        return PlaceSet(o.getString("id"), o.optString("name"), o.optLong("date"), list, o.optInt("v", 1), o.optBoolean("partial", false))
    }
}

class PlacesLibrary(private val ctx: Context, private val scope: CoroutineScope) {
    private val dir: File get() = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "places").apply { mkdirs() }

    /** GeoJSON for the map, delivered by the local map server */
    val geoJsonFile: File get() = File(dir, "all.geojson")

    private val _sets = MutableStateFlow<List<PlaceSet>>(emptyList())
    val sets = _sets.asStateFlow()

    sealed class Status {
        object Waiting : Status()
        data class Running(val bytes: Long, val part: Int, val parts: Int) : Status()
        data class Failed(val message: String) : Status()
    }

    /** Waiting, running or failed downloads per region ID */
    private val _status = MutableStateFlow<Map<String, Status>>(emptyMap())
    val status = _status.asStateFlow()

    /** Increased when the places change (redraw the map) */
    private val _version = MutableStateFlow(0)
    val version = _version.asStateFlow()

    private val prefs = ctx.getSharedPreferences("map", Context.MODE_PRIVATE)

    /** Which kinds of places are visible on the map */
    private val _visible = MutableStateFlow(loadVisible())
    val visible = _visible.asStateFlow()

    private fun loadVisible(): Set<PlaceKind> {
        // Since Rucksack 0.11.0 all kinds are visible (also bunkers); an earlier choice is reset once
        val default = PlaceKind.entries.toSet()
        val saved = prefs.getString("placeKinds2", null) ?: return default
        val codes = saved.split(',')
        // Kinds that did not exist at the last choice are visible
        val known = prefs.getString("placeKindsKnown2", null)?.split(',') ?: PlaceKind.entries.map { it.code }
        return PlaceKind.entries.filter { it.code in codes || (it.code !in known && it in default) }.toSet()
    }

    fun setVisible(kind: PlaceKind, on: Boolean) {
        _visible.update { if (on) it + kind else it - kind }
        prefs.edit()
            .putString("placeKinds2", _visible.value.joinToString(",") { it.code })
            .putString("placeKindsKnown2", PlaceKind.entries.joinToString(",") { it.code })
            .apply()
    }

    // Queue: always only one request to the Overpass servers (the public servers allow few at a time)
    private val queue = ArrayDeque<RegionDef>()
    private var worker: Job? = null

    fun init() {
        scope.launch(Dispatchers.IO) {
            val loaded = dir.listFiles { f -> f.name.endsWith(".json") }?.mapNotNull { f ->
                try {
                    PlaceParser.fromJson(f.readText())
                } catch (e: Exception) {
                    Log.w(TAG, "Orte ${f.name}", e)
                    null
                }
            }.orEmpty()
            _sets.value = loaded.sortedBy { it.name }
            writeMapFile()
        }
    }

    private fun fileFor(id: String) = File(dir, "$id.json")

    fun has(r: RegionDef) = _sets.value.any { it.id == r.id }

    val totalPlaces: Int get() = _sets.value.sumOf { it.places.size }

    /** Put a country into the queue */
    fun download(r: RegionDef, allowMetered: Boolean = false) = downloadAll(listOf(r), allowMetered)

    /** Without [allowMetered] the countries wait for Wi-Fi */
    fun downloadAll(regions: List<RegionDef>, allowMetered: Boolean = false) {
        allowMobile = allowMetered
        // nearest countries first (centre of the map or location)
        val c = app.rucksage.RucksageApp.instanceOrNull?.viewCenter
        val ordered = if (c == null) regions else regions.sortedBy { it.distanceTo(c.first, c.second) }
        synchronized(queue) {
            for (r in ordered) {
                if (queue.any { it.id == r.id } || _status.value[r.id] is Status.Running) continue
                queue.addLast(r)
                _status.update { it + (r.id to Status.Waiting) }
            }
            if (worker?.isActive != true) worker = scope.launch(Dispatchers.IO) { work() }
        }
    }

    /** Cancel waiting downloads (the running one is finished) */
    fun cancelWaiting() {
        synchronized(queue) {
            queue.forEach { r -> _status.update { it - r.id } }
            queue.clear()
        }
    }

    @Volatile
    private var allowMobile = false

    private suspend fun work() {
        while (true) {
            while (!NetState.now(ctx).allows(allowMobile)) {
                if (synchronized(queue) { queue.isEmpty() }) return
                kotlinx.coroutines.delay(3000)
            }
            val r = synchronized(queue) { queue.removeFirstOrNull() } ?: return
            fetch(r)
        }
    }

    private fun fetch(r: RegionDef) {
        if (fetchPrepared(r)) return
        val parts: List<DoubleArray?> = PlaceParser.tiles(r) ?: listOf(null)
        val found = LinkedHashMap<String, Place>()
        var bytes = 0L
        var failed = 0
        lastError = null
        badServers.clear()
        _status.update { it + (r.id to Status.Running(0, 1, parts.size)) }
        for ((i, tile) in parts.withIndex()) {
            val done = bytes
            val res = fetchArea(r, tile ?: r.area.let { doubleArrayOf(it.minLat, it.minLon, it.maxLat, it.maxLon) }, 0, i,
                { b -> _status.update { it + (r.id to Status.Running(done + b, i + 1, parts.size)) } }) { key, p ->
                if (PlaceParser.inRegion(r, p.lat, p.lon)) found[key] = p
            }
            if (res >= 0) bytes += res else failed++
        }
        if (failed == parts.size || found.isEmpty() && failed > 0) {
            _status.update {
                it + (r.id to Status.Failed(tr(
                    "Download failed ($lastError). The public servers are often overloaded – try again later.",
                )))
            }
            return
        }
        save(PlaceSet(r.id, r.name, System.currentTimeMillis(), found.values.toList(), partial = failed > 0))
    }

    private fun save(set: PlaceSet) {
        val tmp = File(dir, "${set.id}.tmp")
        tmp.writeText(PlaceParser.toJson(set))
        tmp.renameTo(fileFor(set.id))
        _sets.update { l -> (l.filter { it.id != set.id } + set).sortedBy { it.name } }
        _status.update { it - set.id }
        writeMapFile()
    }

    /**
     * Get the prepared file for the whole country (one small file per country, built monthly from
     * OpenStreetMap). Spares the Overpass servers and is much faster. false = not available.
     */
    private fun fetchPrepared(r: RegionDef): Boolean =
        placesUrl.split(',').map { it.trim().trimEnd('/') }.filter { it.isNotEmpty() }.any { fetchPrepared(r, it) }

    private fun fetchPrepared(r: RegionDef, base: String): Boolean {
        if (r.iso.length != 2) return false
        _status.update { it + (r.id to Status.Running(0, 1, 1)) }
        try {
            val c = URL("$base/${r.iso.uppercase()}.json.gz").openConnection() as HttpURLConnection
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", USER_AGENT)
            if (c.responseCode != 200) {
                Log.i(TAG, "No prepared file for ${r.iso}: HTTP ${c.responseCode}")
                c.disconnect()
                return false
            }
            val found = LinkedHashMap<String, Place>()
            CountingStream(c.inputStream) { b -> _status.update { it + (r.id to Status.Running(b, 1, 1)) } }.use { raw ->
                java.util.zip.GZIPInputStream(raw).use { PlaceParser.parseOverpass(it) { key, p -> found[key] = p } }
            }
            c.disconnect()
            if (found.isEmpty()) return false
            save(PlaceSet(r.id, r.name, System.currentTimeMillis(), found.values.toList()))
            return true
        } catch (e: InterruptedException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Fertige Datei ${r.iso}", e)
            return false
        }
    }

    @Volatile
    private var lastError: String? = null

    /** Servers that refuse in general in this run (e.g. HTTP 403/406) */
    private val badServers = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * Load one area. If it fails on all servers (overloaded, timeout) it is split into four
     * smaller areas (down to about 0.25°). Result: bytes loaded, or -1 if something is missing.
     */
    private fun fetchArea(r: RegionDef, box: DoubleArray, depth: Int, seed: Int, onBytes: (Long) -> Unit, onPlace: (String, Place) -> Unit): Long {
        val res = fetchPart(r, box, seed, onBytes, onPlace)
        if (res >= 0) return res
        if (depth >= 2 || box[2] - box[0] < 0.3) return -1
        val midLat = (box[0] + box[2]) / 2
        val midLon = (box[1] + box[3]) / 2
        var total = 0L
        var ok = true
        for ((j, q) in listOf(
            doubleArrayOf(box[0], box[1], midLat, midLon), doubleArrayOf(box[0], midLon, midLat, box[3]),
            doubleArrayOf(midLat, box[1], box[2], midLon), doubleArrayOf(midLat, midLon, box[2], box[3]),
        ).withIndex()) {
            if (r.area.let { a -> q[2] < a.minLat || q[0] > a.maxLat || q[3] < a.minLon || q[1] > a.maxLon }) continue
            val done = total
            val sub = fetchArea(r, q, depth + 1, seed + j + 1, { b -> onBytes(done + b) }, onPlace)
            if (sub >= 0) total += sub else ok = false
        }
        return if (ok) total else -1
    }

    /** Get a rectangle from one of the servers; the servers take turns so that none carries the load alone. */
    private fun fetchPart(r: RegionDef, box: DoubleArray, seed: Int, onBytes: (Long) -> Unit, onPlace: (String, Place) -> Unit): Long {
        val body = "data=" + URLEncoder.encode(PlaceParser.query(r, box), "UTF-8")
        val order = SERVERS.indices.map { SERVERS[(it + seed) % SERVERS.size] }.filter { it !in badServers }
        for (server in order) {
            var attempt = 0
            while (attempt < 2) {
                attempt++
                try {
                    val c = URL(server).openConnection() as HttpURLConnection
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.connectTimeout = 20_000
                    c.readTimeout = 150_000
                    c.setRequestProperty("User-Agent", USER_AGENT)
                    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    c.outputStream.use { it.write(body.toByteArray()) }
                    val code = c.responseCode
                    if (code == 429) {
                        // too many requests: wait briefly, then try again
                        lastError = "HTTP 429"
                        c.disconnect()
                        Thread.sleep(20_000)
                        continue
                    }
                    if (code != 200) {
                        lastError = "HTTP $code"
                        if (code == 403 || code == 406) badServers += server
                        c.disconnect()
                        break // next server
                    }
                    val counting = CountingStream(c.inputStream, onBytes)
                    val got = HashMap<String, Place>()
                    counting.use { PlaceParser.parseOverpass(it) { key, p -> got[key] = p } }
                    c.disconnect()
                    got.forEach(onPlace)
                    return counting.count
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Orte $server", e)
                    lastError = e.message?.take(80) ?: e.javaClass.simpleName
                    break // next server
                }
            }
        }
        return -1
    }

    /** Write the GeoJSON file for the map again */
    private fun writeMapFile() {
        try {
            val tmp = File(dir, "all.tmp")
            tmp.bufferedWriter().use { PlaceParser.writeGeoJson(_sets.value, it) }
            tmp.renameTo(geoJsonFile)
        } catch (e: Exception) {
            Log.w(TAG, "Kartendatei", e)
        }
        _version.value++
    }

    fun delete(id: String) {
        fileFor(id).delete()
        _sets.update { l -> l.filter { it.id != id } }
        _status.update { it - id }
        scope.launch(Dispatchers.IO) { writeMapFile() }
    }

    fun clearError(id: String) {
        _status.update { if (it[id] is Status.Failed) it - id else it }
    }

    private class CountingStream(private val inner: InputStream, private val onCount: (Long) -> Unit) : InputStream() {
        var count = 0L
            private set
        private var last = 0L
        private fun add(k: Int) {
            if (k > 0) count += k
            if (count - last > 200_000) {
                last = count
                onCount(count)
            }
        }
        override fun read(): Int = inner.read().also { if (it >= 0) add(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { add(it) }
        override fun close() = inner.close()
    }

    companion object {
        private const val TAG = "Places"
        // Public Overpass servers; the next one if overloaded
        private const val USER_AGENT = "Rucksage-Android/0.1 (offline emergency app)"
        /** Address of the prepared country files (empty = none); can be changed for tests */
        @Volatile
        internal var placesUrl: String = app.rucksage.BuildConfig.PLACES_URL
        private val SERVERS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
        )
    }
}
