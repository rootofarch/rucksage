package app.rucksage.finds

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class FindTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun newPhoto(name: String) = tmp.newFile(name).apply { writeText(name) }

    private fun FindStore.save(time: Long, place: FindPlace? = null, vararg photos: File = arrayOf(newPhoto("p$time.jpg"))) = add(photos.toList(), time) { id, names ->
        Find(id, time, names, Confidence.POSSIBLE, listOf(Candidate("Amanita phalloides", 0.8f), Candidate("Amanita citrina", 0.1f)), listOf("Amanita phalloides"), place)
    }

    @Test
    fun savedFindsSurviveARestart() {
        val dir = tmp.newFolder("finds")
        val s = FindStore(dir)
        val a = s.save(1000, FindPlace(41.5, 29.25, 12f))
        val b = s.save(2000)
        s.update(a.id) { it.copy(note = "under a \"beech\" & <oak>\nIğdır") }
        val again = FindStore(dir)
        assertEquals(listOf(b.id, a.id), again.finds.value.map { it.id })
        assertEquals(s.finds.value, again.finds.value)
        assertEquals(FindPlace(41.5, 29.25, 12f), again.get(a.id)!!.place)
        assertTrue(again.photo(b)!!.exists())
    }

    @Test
    fun photosAreCopiedAndDeletedWithTheFind() {
        val s = FindStore(tmp.newFolder("finds"))
        val src = newPhoto("x.jpg")
        val src2 = newPhoto("y.jpg")
        val f = s.save(5, null, src, src2)
        src.delete()
        assertEquals(2, f.photos.size)
        assertEquals("y.jpg", s.photo(f.photos[1]).readText())
        s.delete(f.id)
        assertTrue(s.finds.value.isEmpty())
        assertFalse(s.photo(f.photos[0]).exists())
        s.update(f.id) { it.copy(note = "late location") } // must not bring it back
        assertTrue(s.finds.value.isEmpty())
    }

    @Test
    fun twoFindsInTheSameMillisecondGetTheirOwnIds() {
        val s = FindStore(tmp.newFolder("finds"))
        assertEquals(setOf(7L, 8L), setOf(s.save(7, null, newPhoto("a.jpg")).id, s.save(7, null, newPhoto("b.jpg")).id))
    }

    @Test
    fun aDamagedFileIsKept() {
        val dir = tmp.newFolder("finds")
        File(dir, "finds.json").writeText("{\"finds\": [{\"id\"")
        val s = FindStore(dir)
        assertTrue(s.damaged && s.finds.value.isEmpty())
        s.save(1)
        assertEquals("{\"finds\": [{\"id\"", File(dir, "finds-damaged.json").readText())
    }

    @Test
    fun anUnknownFindHasNoName() {
        val f = Find(1, 0, emptyList(), Confidence.UNKNOWN, listOf(Candidate("Amanita phalloides", 0.2f)))
        assertEquals("", f.scientific)
    }

    @Test
    fun exports() {
        val s = FindStore(tmp.newFolder("finds"))
        s.save(0, FindPlace(41.0123456789, -29.5))
        s.save(86_400_000)
        s.update(0) { it.copy(note = "a < b & \"c\"\u0001") }
        val finds = s.finds.value
        val gpx = FindExport.gpx(finds) { "Köygöçüren & co" }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(gpx.toByteArray()))
        val w = doc.getElementsByTagName("wpt")
        assertEquals(1, w.length) // the one without a place is left out
        assertEquals("41.012346", w.item(0).attributes.getNamedItem("lat").nodeValue)
        assertEquals("Köygöçüren & co", doc.getElementsByTagName("name").item(0).textContent)
        assertEquals("1970-01-01T00:00:00Z", doc.getElementsByTagName("time").item(0).textContent)

        val fc = JSONObject(FindExport.geoJson(finds) { "x" }).getJSONArray("features")
        assertEquals(2, fc.length())
        assertTrue(fc.getJSONObject(0).isNull("geometry"))
        // GeoJSON order is longitude, latitude
        assertEquals(-29.5, fc.getJSONObject(1).getJSONObject("geometry").getJSONArray("coordinates").getDouble(0), 1e-9)

        val out = ByteArrayOutputStream()
        FindExport.write(FindExport.Format.ZIP, finds, { "x" }, s::photo, out)
        val names = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z -> generateSequence { z.nextEntry?.name }.toList() }
        assertEquals(setOf("finds.gpx", "finds.geojson", "photos/0-0.jpg", "photos/86400000-0.jpg"), names.toSet())
    }
}
