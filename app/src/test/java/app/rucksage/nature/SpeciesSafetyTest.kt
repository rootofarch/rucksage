package app.rucksage.nature

import app.rucksage.core.Lang
import app.rucksage.ui.SpeciesFilter
import app.rucksage.ui.SpeciesQuick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Safety rules of the species list: edibility only for a short reviewed list, and no silent gaps in dangerous genera. */
class SpeciesSafetyTest {
    private val file = File("src/main/assets/nature/species.tsv")
    private val all: List<Species> by lazy { file.bufferedReader().use { SpeciesTable.readList(it) } }
    private fun sp(name: String) = all.first { it.scientific == name }

    @Test
    fun edibilityIsRareAndNeverNextToAWarning() {
        val edible = all.filter { it.edible }
        assertTrue(edible.size in 1..100)
        assertTrue(edible.filter { it.danger.isNotBlank() || it.inedible }.joinToString { it.scientific }, edible.none { it.danger.isNotBlank() || it.inedible })
        // listed as food in Wikidata, but they cause poisoning
        for (n in listOf("Lactarius pubescens", "Lactarius torminosus", "Russula luteotacta", "Agaricus moelleri")) {
            assertFalse(n, sp(n).edible)
            assertTrue(n, sp(n).danger.isNotBlank())
        }
    }

    @Test
    fun lookalikesAreDangerousAndHaveFeatures() {
        val similar = File("src/main/assets/nature/similar.tsv").bufferedReader().use { SpeciesExtras.parseSimilar(it) }
        assertTrue(similar.size > 100)
        assertTrue(similar.values.flatten().all { all[it].danger.isNotBlank() })
        for (n in listOf("Lactarius deliciosus", "Cantharellus cibarius", "Agaricus campestris", "Morchella esculenta", "Allium ursinum",
            "Armillaria mellea", "Daucus carota", "Amanita rubescens", "Macrolepiota procera", "Chlorophyllum rhacodes", "Symphytum officinale", "Vaccinium myrtillus", "Sambucus nigra", "Gentiana lutea", "Pleurotus ostreatus")) {
            val partners = Distinguish.partners(n)
            assertTrue(n, partners.isNotEmpty() && partners.all { sp(it).danger.isNotBlank() })
            assertTrue(n, partners.all { Distinguish.text(n, it) != null && Distinguish.text(it, n) != null })
        }
        assertEquals(null, Distinguish.text("Lactarius deliciosus", "Amanita phalloides"))
    }

    @Test
    fun photosFitThePackAndNameTheirAuthor() {
        val pack = File("../packs/photos-1.pack")
        val photos = SpeciesExtras.readIndex(pack)
        assertTrue(photos.size > 4000)
        assertTrue(photos.values.all { it.offset + it.length <= pack.length() && Regex("\\((CC BY(-SA)? 4\\.0|CC0|public domain)\\)$").containsMatchIn(it.credit) })
        // jede Stelle beginnt wirklich mit einem WebP-Bild
        java.io.RandomAccessFile(pack, "r").use { f ->
            photos.values.filterIndexed { i, _ -> i % 50 == 0 }.forEach { f.seek(it.offset); assertEquals("RIFF", ByteArray(4).also { b -> f.readFully(b) }.decodeToString()) }
        }
    }

    @Test
    fun turkishNames() {
        Lang.select(Lang.Choice.TR)
        assertEquals("Kanlıca", sp("Lactarius deliciosus").displayName)
        assertTrue(sp("Amanita phalloides").displayName.startsWith("Köygöçüren"))
        assertEquals("Eastern American jack-o'-lantern", sp("Omphalotus illudens").displayName)
        Lang.select(Lang.Choice.DE)
    }

    @Test
    fun dangerousGeneraAlwaysWarn() {
        val genera = setOf(
            "Amanita", "Galerina", "Cortinarius", "Lepiota", "Gyromitra", "Inocybe", "Conocybe", "Pholiotina",
            "Aconitum", "Cicuta", "Colchicum", "Digitalis", "Datura", "Taxus",
            "Crotalus", "Bungarus", "Naja", "Micrurus", "Vipera", "Bothrops", "Latrodectus", "Loxosceles", "Conus",
        )
        val silent = all.filter { it.scientific.substringBefore(' ') in genera && (it.danger.isBlank() || it.dangerEn.isBlank()) }
        assertTrue(silent.joinToString { it.scientific }, silent.isEmpty())
    }

    @Test
    fun knownPoisonousSpeciesWarn() {
        for (n in listOf("Ageratina altissima", "Actaea pachypoda", "Tricholoma equestre", "Pleurocybella porrigens", "Amanita phalloides", "Conium maculatum")) {
            assertTrue(n, sp(n).danger.isNotBlank())
        }
        // an own, more precise warning is not replaced by the one of the genus
        assertTrue(sp("Amanita phalloides").danger.contains("tödlich"))
        assertFalse(sp("Amanita phalloides").danger.contains("Gattung"))
    }

    @Test
    fun quickFiltersOnlyWarn() {
        Lang.select(Lang.Choice.DE)
        assertTrue(SpeciesQuick.POISONOUS.test(sp("Amanita phalloides")))
        assertFalse(SpeciesQuick.POISONOUS.test(sp("Vipera berus")))
        assertTrue(SpeciesQuick.DANGEROUS.test(sp("Vipera berus")))
        assertTrue(SpeciesQuick.DANGEROUS.test(sp("Bungarus candidus")))
        assertEquals(listOf(SpeciesQuick.POISONOUS), SpeciesQuick.entries.filter { it.availableFor(SpeciesFilter.FUNGI) })
        assertEquals(listOf(SpeciesQuick.DANGEROUS), SpeciesQuick.entries.filter { it.availableFor(SpeciesFilter.BIRDS) })
        assertEquals(2, SpeciesQuick.entries.size)
    }

    @Test
    fun doubtfulResultsNameTheGenusAtMost() {
        fun r(p: Float) = Ranking(listOf(SpeciesHit(sp("Lactarius deliciosus"), p, 0.7f)), 0.7f)
        assertEquals(Ranking.Level.SURE, r(0.96f).level)
        assertEquals(Ranking.Level.POSSIBLE, r(0.9f).level)
        assertEquals(Ranking.Level.POSSIBLE, r(0.6f).level)
        assertEquals(Ranking.Level.UNKNOWN, r(0.49f).level)
        assertEquals(Ranking.Level.UNKNOWN, Ranking(emptyList(), 0f).level)
    }

    @Test
    fun severalPhotosCountEqually() {
        val m = NatureEngine.meanEmbedding(listOf(floatArrayOf(10f, 0f), floatArrayOf(0f, 1f)))
        assertEquals(m[0], m[1], 1e-5f)
    }

    @Test
    fun warningsHaveTwoLevelsAndReachBeyondTheShownSuggestions() {
        assertEquals(Species.Severity.DEADLY, sp("Amanita phalloides").severity)
        assertEquals(Species.Severity.DEADLY, sp("Colchicum autumnale").severity)
        assertEquals(Species.Severity.HARMFUL, sp("Lactarius torminosus").severity)
        assertEquals(Species.Severity.NONE, sp("Lactarius deliciosus").severity)
        fun risk(rank: Int, n: String, p: Float) = SpeciesTable.isRisk(rank, SpeciesHit(sp(n), p, 0.7f))
        assertTrue(risk(15, "Amanita phalloides", 0.003f))
        assertFalse(risk(15, "Amanita phalloides", 0.001f))
        assertFalse(risk(3, "Lactarius torminosus", 0.003f))
        assertTrue(risk(0, "Lactarius torminosus", 0.003f))
        assertFalse(risk(0, "Lactarius deliciosus", 1f))
    }

    @Test
    fun photoQualityFindsBlurAndDarkness() {
        val n = 300
        fun img(f: (Int, Int) -> Int) = IntArray(n * n) { val v = f(it % n, it / n); (255 shl 24) or (v shl 16) or (v shl 8) or v }
        assertEquals(null, PhotoQuality.check(img { x, y -> if ((x / 6 + y / 6) % 2 == 0) 220 else 40 }, n, n))
        assertEquals(PhotoQuality.BLURRY, PhotoQuality.check(img { x, _ -> 60 + x / 3 }, n, n))
        assertEquals(PhotoQuality.DARK, PhotoQuality.check(img { x, y -> if ((x / 6 + y / 6) % 2 == 0) 20 else 2 }, n, n))
    }
}
