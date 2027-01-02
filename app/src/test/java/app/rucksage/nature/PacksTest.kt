package app.rucksage.nature

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PacksTest {
    private val list = PackList(File("src/main/assets/nature/packs.json").readText())

    @Test
    fun everyFileIsPinnedAndHasAChecksum() {
        assertTrue(list.all.isNotEmpty())
        assertEquals(Pack.FULL, list.available.first())
        for (f in list.all) {
            assertTrue(f.name, f.bytes > 1_000_000 && f.sources.isNotEmpty())
            // GitHub nimmt keine Dateien ab 100 MB
            if (f.sources.any { "githubusercontent" in it.url }) assertTrue(f.name, f.bytes < 100_000_000)
            assertTrue(f.name, f.sources.all { it.url.startsWith("https://") && Regex("[0-9a-f]{64}").matches(it.sha256) && Regex("/[0-9a-f]{40}/").containsMatchIn(it.url) })
            assertFalse(f.accepts(""))
        }
        assertEquals(list.all.distinctBy { it.name }.size, list.all.size)
    }

    @Test
    fun localFilesMatchTheList() {
        for (f in list.all) {
            val local = File("../packs/${f.name}")
            if (local.exists()) assertTrue(f.name, f.accepts(NatureEngine.sha256(local)) && f.bytes == local.length())
        }
    }

    /** Häufige Giftpflanzen, bei denen bis 0.3 der Hinweis fehlte (tools/nature/world/danger_garden.py) */
    @Test
    fun commonPoisonousPlantsCarryAWarning() {
        val danger = File("src/main/assets/nature/species.tsv").readLines().map { it.split('\t') }.associate { it[0] to it.getOrElse(6) { "" } }
        for (n in listOf("Ornithogalum umbellatum", "Narcissus tazetta", "Galanthus nivalis", "Hyacinthoides non-scripta", "Ranunculus acris",
            "Lupinus polyphyllus", "Hedera helix", "Drimia maritima", "Chelidonium majus", "Convallaria majalis", "Colchicum autumnale", "Xanthium strumarium"))
            assertTrue(n, danger.getValue(n).isNotBlank())
    }

    @Test
    fun recommendsTheSmallOneForOldPhones() {
        assertEquals(Pack.LITE, PackList.recommend(2_900_000_000, 20_000_000_000)) // Xperia Z5, 3 GB
        assertEquals(Pack.FULL, PackList.recommend(3_700_000_000, 20_000_000_000)) // «4 GB»
        assertEquals(Pack.LITE, PackList.recommend(8_000_000_000, 900_000_000))    // fast voll
        assertEquals(Pack.FULL, PackList.recommend(8_000_000_000, -1))             // Platz unbekannt
    }

    /** Version 2 der Tabelle: nur ein Teil der Arten, Zuschläge zählen trotzdem nach ihrem Platz in der ganzen Liste */
    @Test
    fun smallTablePointsIntoTheWholeList() {
        val b = ByteBuffer.allocate(16 + 16 + 3 * 2 * 4 + 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RKEM".toByteArray()).putInt(2).putInt(2).putInt(2)
        b.putFloat(10f).putFloat(0f).putFloat(1f).putFloat(0.1f)
        b.putInt(1).putInt(3)
        b.putFloat(0.01f).putFloat(0.01f).putFloat(0f).putFloat(0f)
        b.put(byteArrayOf(100, 0, 0, 100))
        b.rewind()
        val t = SpeciesTable.read(b, "A a\nB b\nC c\nD d\n".reader().buffered())
        assertEquals(listOf("B b", "D d"), t.species.map { it.scientific })
        assertEquals("B b", t.rank(floatArrayOf(1f, 0.5f)).top?.species?.scientific)
        assertEquals("D d", t.rank(floatArrayOf(1f, 0.5f), bonus = floatArrayOf(0f, 0f, 0f, 20f)).top?.species?.scientific)
        assertEquals(0.1f, t.rank(floatArrayOf(1f, 0f)).lifeFrom)
    }

    private fun tiny(scale: Float, place: IntArray, rows: Array<ByteArray>): SpeciesTable {
        val n = place.size
        val b = ByteBuffer.allocate(32 + 12 * n + 2 * n).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RKEM".toByteArray()).putInt(2).putInt(n).putInt(2).putFloat(scale).putFloat(0f).putFloat(1f).putFloat(0f)
        place.forEach { b.putInt(it) }
        repeat(n) { b.putFloat(0.01f) }
        repeat(n) { b.putFloat(0f) }
        rows.forEach { b.put(it) }
        b.rewind()
        return SpeciesTable.read(b, "A a\nB b\nC c\n".reader().buffered())
    }

    /** Die zweite Tabelle verteilt nur die Wahrscheinlichkeit der Pflanzen und Pilze neu; die der Tiere bleibt gleich */
    @Test
    fun plantTableLeavesAnimalsAlone() {
        val whole = tiny(5f, intArrayOf(0, 1, 2), arrayOf(byteArrayOf(100, 0), byteArrayOf(90, 40), byteArrayOf(0, 100)))
        val plants = tiny(5f, intArrayOf(0, 1), arrayOf(byteArrayOf(0, 100), byteArrayOf(100, 0)))
        val v = floatArrayOf(1f, 0.2f)
        fun p(r: Ranking, n: String) = r.hits.first { it.species.scientific == n }.probability
        val before = whole.rank(v)
        val after = whole.rank(v, plants = plants)
        assertEquals(p(before, "C c"), p(after, "C c"), 1e-6f)
        assertEquals(1f, after.hits.sumOf { it.probability.toDouble() }.toFloat(), 1e-5f)
        assertTrue(p(after, "B b") > p(after, "A a") && p(before, "B b") < p(after, "B b"))
    }

    private fun argb(f: File): Triple<IntArray, Int, Int> {
        val img = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java).invoke(null, f)!!
        val c = img.javaClass
        val w = c.getMethod("getWidth").invoke(img) as Int
        val h = c.getMethod("getHeight").invoke(img) as Int
        val px = IntArray(w * h)
        val t = Int::class.javaPrimitiveType!!
        c.getMethod("getRGB", t, t, t, t, IntArray::class.java, t, t).invoke(img, 0, 0, w, h, px, 0, w)
        return Triple(px, w, h)
    }

    /** Die App gibt dieselben Antworten wie die Messung in benchmark/v3: V3_PHOTOS=Ordner mit Fotos, V3_MODEL=grosses Modell */
    @Test
    fun sameAnswersAsTheBenchmark() {
        val photos = System.getenv("V3_PHOTOS")
        org.junit.Assume.assumeTrue(photos != null)
        val regions = app.rucksage.maps.Regions.parse(File("src/main/assets/maps/regions.json").readText())
        fun read(name: String) = File("../packs/$name").inputStream().buffered().use { b -> File("src/main/assets/nature/species.tsv").bufferedReader().use { SpeciesTable.read(b, it) } }
        val whole = read(list.table(Pack.FULL).name)
        val range = SpeciesRange.read(File("src/main/assets/nature/range.bin").readBytes(), whole.size)
        val finds = File("../benchmark/v3/finds.csv").readLines()
        val head = finds[0].split(',')
        val place = finds.drop(1).map { it.split(',') }.filter { it.size > maxOf(head.indexOf("lat"), head.indexOf("lon")) }
            .associate { c -> c[head.indexOf("id")] to (c[head.indexOf("lat")].toDoubleOrNull() to c[head.indexOf("lon")].toDoubleOrNull()) }
        for ((pack, model, results) in listOf(
            Triple(Pack.LITE, "../packs/" + list.model(Pack.LITE).name, "results_lite.csv"), Triple(Pack.FULL, System.getenv("V3_MODEL"), "results.csv"))) {
            val t = if (pack == Pack.LITE) read(list.table(pack).name) else whole
            val plants = list.plants(pack)?.let { read(it.name) }
            val lines = File("../benchmark/v3/$results").readLines()
            val h = lines[0].split(',')
            var same = 0
            var n = 0
            Encoder(model, 3).use { enc ->
                for (l in lines.drop(1).filterIndexed { i, _ -> i % 50 == 0 }) {
                    val c = l.split(',')
                    val (la, lo) = place[c[0]] ?: continue
                    if (la == null || lo == null) continue
                    val (px, w, hh) = argb(File(photos, c[0] + ".jpg"))
                    val region = regions.firstOrNull { it.area.contains(lo, la) }
                    val r = t.rank(enc.embed(Preprocess.toTensor(px, w, hh)), bonus = region?.let { range.bonus(it, regions, whole.size) }, plants = plants)
                    n++
                    if (r.top?.species?.scientific == c[h.indexOf("first")]) same++
                }
                val grey = r(t, plants, enc)
                assertTrue("$pack grey: ${grey.level}", grey.level == Ranking.Level.UNKNOWN)
            }
            println("$pack: $same of $n first guesses as in the benchmark")
            assertTrue("$pack $same of $n", same >= n * 0.9)
        }
    }

    private fun r(t: SpeciesTable, plants: SpeciesTable?, enc: Encoder) =
        t.rank(enc.embed(Preprocess.toTensor(IntArray(400 * 400) { 0xFF808080.toInt() }, 400, 400)), plants = plants)
}
