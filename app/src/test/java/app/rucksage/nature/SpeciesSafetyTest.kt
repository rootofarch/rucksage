package app.rucksage.nature

import app.rucksage.core.Lang
import app.rucksage.ui.SpeciesFilter
import app.rucksage.ui.SpeciesQuick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Safety rules of the species list: no edibility data, and no silent gaps in dangerous genera. */
class SpeciesSafetyTest {
    private val file = File("src/main/assets/nature/species.tsv")
    private val all: List<Species> by lazy { file.bufferedReader().use { SpeciesTable.readList(it) } }
    private fun sp(name: String) = all.first { it.scientific == name }

    @Test
    fun listContainsNoEdibilityData() {
        file.useLines { lines -> assertTrue(lines.all { it.count { c -> c == '\t' } <= 6 }) }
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
}
