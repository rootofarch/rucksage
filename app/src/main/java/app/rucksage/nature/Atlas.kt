package app.rucksage.nature

import android.content.Context
import app.rucksage.core.tr
import app.rucksage.maps.RegionDef
import app.rucksage.maps.continentLabel
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Where which species occur: per country the species observed since 2000 (data: GBIF.org),
 * most common first. A small file inside the app, so it works offline.
 */
class SpeciesRange private constructor(
    val regionIds: List<String>,
    private val perRegion: List<IntArray>,
    private val bits: LongArray,
    private val words: Int,
) {
    private val regionIndex = regionIds.withIndex().associate { it.value to it.index }

    /** Region IDs (e.g. «CHE») where the species has been recorded */
    fun regionsOf(speciesIndex: Int): List<String> {
        if (speciesIndex < 0 || (speciesIndex + 1) * words > bits.size) return emptyList()
        val out = ArrayList<String>()
        for (w in 0 until words) {
            var v = bits[speciesIndex * words + w]
            while (v != 0L) {
                val b = java.lang.Long.numberOfTrailingZeros(v)
                out += regionIds[w * 64 + b]
                v = v and (v - 1)
            }
        }
        return out
    }

    /** Species indices in a region, most common first */
    fun speciesIn(regionId: String): IntArray = regionIndex[regionId]?.let { perRegion[it] } ?: IntArray(0)

    /** Bonus per species for a country (see [Atlas.locationBonus]) */
    fun bonus(region: RegionDef, all: List<RegionDef>, n: Int): FloatArray {
        val b = FloatArray(n)
        for (r in all) {
            if (r.continent != region.continent || r.id == region.id) continue
            for (i in speciesIn(r.id)) if (i < n) b[i] = Atlas.CONTINENT_BONUS
        }
        for (i in speciesIn(region.id)) if (i < n) b[i] = Atlas.COUNTRY_BONUS
        return b
    }

    fun occursIn(speciesIndex: Int, regionId: String): Boolean {
        val r = regionIndex[regionId] ?: return false
        if (speciesIndex < 0) return false
        return bits[speciesIndex * words + r / 64] and (1L shl (r % 64)) != 0L
    }

    companion object {
        fun read(data: ByteArray, speciesCount: Int): SpeciesRange {
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val magic = String(data, 0, 4, Charsets.US_ASCII)
            require(magic == "RKRG") { "Invalid distribution data" }
            b.position(4)
            // Version 1: species index with 2 bytes, version 2: with 3 bytes (more than 65,000 species)
            val version = b.short.toInt()
            require(version == 1 || version == 2)
            val n = b.short.toInt() and 0xFFFF
            val ids = ArrayList<String>(n)
            val lists = ArrayList<IntArray>(n)
            repeat(n) {
                val len = b.get().toInt() and 0xFF
                val id = ByteArray(len)
                b.get(id)
                ids += String(id, Charsets.US_ASCII)
                val count = b.int
                val arr = IntArray(count)
                if (version == 1) {
                    for (k in 0 until count) arr[k] = b.short.toInt() and 0xFFFF
                } else {
                    for (k in 0 until count) {
                        val lo = b.short.toInt() and 0xFFFF
                        val hi = b.get().toInt() and 0xFF
                        arr[k] = lo or (hi shl 16)
                    }
                }
                lists += arr
            }
            val words = (n + 63) / 64
            val bits = LongArray(speciesCount * words)
            lists.forEachIndexed { r, arr ->
                for (sp in arr) {
                    if (sp < speciesCount) bits[sp * words + r / 64] = bits[sp * words + r / 64] or (1L shl (r % 64))
                }
            }
            return SpeciesRange(ids, lists, bits, words)
        }
    }
}

/** Species list and distribution, loaded when needed (without the large image data of the recognition). */
class Atlas(private val ctx: Context, private val regions: () -> List<RegionDef>) {
    @Volatile
    private var loaded: Pair<List<Species>, SpeciesRange>? = null

    /** Loads on the first call (about half a second) – do not call on the UI thread. */
    @Synchronized
    fun data(): Pair<List<Species>, SpeciesRange> = loaded ?: run {
        val list = ctx.assets.open("nature/species.tsv").bufferedReader().use { SpeciesTable.readList(it) }
        val range = SpeciesRange.read(ctx.assets.open("nature/range.bin").use { it.readBytes() }, list.size)
        (list to range).also { loaded = it }
    }

    val species: List<Species> get() = data().first
    val range: SpeciesRange get() = data().second

    fun byScientific(name: String): Species? = species.firstOrNull { it.scientific.equals(name, ignoreCase = true) }

    fun regionById(id: String): RegionDef? = regions().firstOrNull { it.id == id }

    /** Country at a place (for «What lives here?») */
    fun regionAt(lon: Double, lat: Double): RegionDef? = regions().firstOrNull { it.area.contains(lon, lat) }

    fun regionsOf(s: Species): List<RegionDef> {
        val ids = range.regionsOf(s.index).toSet()
        return regions().filter { it.id in ids }
    }

    /** Species in a country, most common first; optionally only one group or only dangerous ones */
    fun speciesIn(regionId: String, filter: (Species) -> Boolean = { true }): List<Species> {
        val all = species
        return range.speciesIn(regionId).asSequence().map { all[it] }.filter(filter).toList()
    }

    private var bonusCache: Pair<String, FloatArray>? = null

    /**
     * Bonus for the recognition: species recorded in the photo's country are preferred,
     * species of the same continent a little less. So the app does not mistake a local plant for
     * a similar one from Australia, but still recognises foreign species when travelling.
     */
    @Synchronized
    fun locationBonus(region: RegionDef): FloatArray {
        bonusCache?.let { if (it.first == region.id) return it.second }
        val b = range.bonus(region, regions(), species.size)
        bonusCache = region.id to b
        return b
    }

    /** Short text about the distribution, e.g. for the AI: «Recorded in 34 countries – Europe: Switzerland, …» */
    fun summary(s: Species, maxPerContinent: Int = 8): String {
        val rs = regionsOf(s)
        if (rs.isEmpty()) return tr("No records in the distribution data.")
        val byContinent = rs.groupBy { it.continent }.toList().sortedByDescending { it.second.size }
        val parts = byContinent.joinToString("; ") { (c, list) ->
            val names = list.map { it.displayName }.sorted()
            continentLabel(c) + ": " + names.take(maxPerContinent).joinToString(", ") +
                if (names.size > maxPerContinent) tr(" and ${names.size - maxPerContinent} more") else ""
        }
        return tr("Recorded in ${rs.size} countries – ") + parts
    }

    companion object {
        /** Both bonuses, LOGIT_SCALE and PRIOR_WEIGHT: benchmark/v3/calibrate.py */
        const val COUNTRY_BONUS = 3.5f
        const val CONTINENT_BONUS = 0.5f
    }
}
