package app.rucksage.finds

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** GPX for other map apps, GeoJSON for GIS tools, ZIP with both and the photos. */
object FindExport {
    enum class Format(val ext: String, val mime: String) {
        GPX("gpx", "application/gpx+xml"),
        GEOJSON("geojson", "application/geo+json"),
        ZIP("zip", "application/zip"),
    }

    fun iso(time: Long): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(time))

    private fun num(d: Double) = "%.6f".format(Locale.ROOT, d)

    /** GPX needs a position, so finds without a place are left out. */
    fun gpx(finds: List<Find>, name: (Find) -> String): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Rucksage\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        for (f in finds) {
            val p = f.place ?: continue
            append("  <wpt lat=\"${num(p.lat)}\" lon=\"${num(p.lon)}\">\n")
            append("    <time>${iso(f.time)}</time>\n")
            append("    <name>${xml(name(f))}</name>\n")
            val desc = listOf(
                if (f.scientific.isBlank()) "not identified" else "${f.scientific}, ${(f.probability * 100).toInt()}% (${f.confidence.name.lowercase()})",
                f.note,
            ).filter { it.isNotBlank() }.joinToString("\n")
            append("    <desc>${xml(desc)}</desc>\n")
            append("    <type>find</type>\n")
            append("  </wpt>\n")
        }
        append("</gpx>\n")
    }

    fun geoJson(finds: List<Find>, name: (Find) -> String): String {
        val features = finds.map { f ->
            val p = f.place
            JSONObject()
                .put("type", "Feature")
                .put("geometry", if (p == null) JSONObject.NULL else JSONObject().put("type", "Point").put("coordinates", JSONArray(listOf(round(p.lon), round(p.lat)))))
                .put(
                    "properties",
                    JSONObject()
                        .put("name", name(f))
                        .put("scientificName", f.scientific)
                        .put("confidence", f.confidence.name.lowercase())
                        .put("probability", Math.round(f.probability * 1000) / 1000.0)
                        .put("possibleDangerous", JSONArray(f.risks))
                        .put("time", iso(f.time))
                        .put("note", f.note)
                        .put("photos", JSONArray(f.photos))
                        .apply { if (p != null && p.accuracy > 0) put("accuracyMetres", Math.round(p.accuracy)) },
                )
        }
        return JSONObject().put("type", "FeatureCollection").put("features", JSONArray(features)).toString(1)
    }

    fun write(format: Format, finds: List<Find>, name: (Find) -> String, photo: (String) -> File, out: OutputStream) {
        when (format) {
            Format.GPX -> out.write(gpx(finds, name).toByteArray())
            Format.GEOJSON -> out.write(geoJson(finds, name).toByteArray())
            Format.ZIP -> ZipOutputStream(out).let { zip ->
                zip.putNextEntry(ZipEntry("finds.gpx"))
                zip.write(gpx(finds, name).toByteArray())
                zip.putNextEntry(ZipEntry("finds.geojson"))
                zip.write(geoJson(finds, name).toByteArray())
                for (n in finds.flatMap { it.photos }) {
                    val f = photo(n).takeIf { it.exists() } ?: continue
                    zip.putNextEntry(ZipEntry("photos/$n"))
                    f.inputStream().use { it.copyTo(zip) }
                }
                zip.finish()
            }
        }
    }

    private fun round(d: Double) = Math.round(d * 1e6) / 1e6

    private fun xml(s: String) = buildString {
        for (c in s) when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            // characters that XML 1.0 does not allow at all
            c < ' ' && c != '\n' && c != '\t' -> append(' ')
            else -> append(c)
        }
    }
}
