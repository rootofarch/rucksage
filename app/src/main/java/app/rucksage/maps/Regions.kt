package app.rucksage.maps

import app.rucksage.core.tr

import app.rucksage.maps.pm.Area
import org.json.JSONArray
import org.json.JSONObject

/** A country or territory from the built-in list (outlines by Natural Earth, public domain). */
data class RegionDef(
    val id: String,
    val iso: String,
    val name: String,
    val continent: String,
    val population: Long,
    val area: Area,
) {
    /** Rough distance in degrees from a point (0 = inside the country) */
    fun distanceTo(lat: Double, lon: Double): Double {
        if (area.contains(lon, lat)) return 0.0
        val dx = maxOf(area.minLon - lon, 0.0, lon - area.maxLon)
        val dy = maxOf(area.minLat - lat, 0.0, lat - area.maxLat)
        return Math.sqrt(dx * dx + dy * dy) + 0.001
    }

    /** Name in the selected language (Android itself delivers country names of the other languages through the ISO code). */
    val displayName: String
        get() {
            val lang = app.rucksage.core.Lang.code
            if (lang == "de" || iso.length != 2) return name
            val n = java.util.Locale("", iso).getDisplayCountry(java.util.Locale(lang))
            return if (n.isBlank() || n.equals(iso, ignoreCase = true)) name else n
        }
}

/** Levels of detail of the offline maps. */
enum class Detail(val maxZoom: Int, private val title: String, private val text: String) {
    OVERVIEW(10, "Overview", "Places, main and minor roads, lakes and forests"),
    DETAILED(14, "Detailed", "All roads and paths, important buildings and places"),
    MAXIMUM(15, "Maximum", "Also every building and all shops, restaurants etc."),
    ;

    val label: String get() = tr(title)
    val description: String get() = tr(text)
}

/** Continents: German names in the data, shown in the selected language. */
fun continentLabel(c: String): String = tr(when (c) {
    "Europa" -> "Europe"
    "Asien" -> "Asia"
    "Afrika" -> "Africa"
    "Nordamerika" -> "North America"
    "Südamerika" -> "South America"
    "Ozeanien" -> "Oceania"
    "Inseln im Ozean" -> "Ocean islands"
    "Antarktis" -> "Antarctica"
    else -> c
})

/** Estimated sizes (in MB) per country and level of detail, computed beforehand. */
class SizeTable(private val sizes: Map<String, IntArray>, val worldOverview: Map<Int, Int>, val build: String) {
    fun megabytes(id: String, detail: Detail): Int? = sizes[id]?.get(detail.ordinal)

    companion object {
        val EMPTY = SizeTable(emptyMap(), emptyMap(), "")

        fun parse(json: String): SizeTable {
            val o = JSONObject(json)
            val s = o.getJSONObject("sizes")
            val map = HashMap<String, IntArray>()
            for (k in s.keys()) {
                val a = s.getJSONArray(k)
                map[k] = IntArray(a.length()) { a.getInt(it) }
            }
            val w = o.optJSONObject("world")
            val world = HashMap<Int, Int>()
            if (w != null) for (k in w.keys()) world[k.toInt()] = w.getInt(k)
            return SizeTable(map, world, o.optString("build"))
        }
    }
}

object Regions {
    fun parse(json: String): List<RegionDef> {
        val arr = JSONArray(json)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val polys = o.getJSONArray("polygons")
            val rings = List(polys.length()) { p ->
                val r = polys.getJSONArray(p)
                DoubleArray(r.length()) { r.getDouble(it) }
            }
            RegionDef(
                id = o.getString("id"),
                iso = o.optString("iso"),
                name = o.getString("name"),
                continent = o.getString("continent"),
                population = o.optLong("pop"),
                area = Area(rings),
            )
        }
    }
}
