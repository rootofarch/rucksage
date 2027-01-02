package app.rucksage.nature

import app.rucksage.core.Lang
import app.rucksage.core.Language
import app.rucksage.core.localized
import app.rucksage.core.tr

import java.io.BufferedReader
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.sqrt

data class Species(
    val scientific: String,
    val german: String,
    val english: String,
    val group: String,      // Pflanze, Pilz, Vogel, Insekt …
    val inatId: Long,
    val danger: String,     // short warning, empty if none is known
    val dangerEn: String = "",
    /** Position in the species list (for the distribution) */
    val index: Int = -1,
    val turkish: String = "",
    /** Listed as edible in reference works (never together with a warning). Show only with the caveat. */
    val edible: Boolean = false,
    /** Listed as inedible or doubtful */
    val inedible: Boolean = false,
    /** Allergy and skin: p pollen, s sting, c contact, u sap and sun, h hairs, f food */
    val allergy: String = "",
) {
    /** Name in the selected language, otherwise the scientific one */
    val displayName: String
        get() = commonName.ifBlank { scientific }

    val hasCommonName: Boolean get() = commonName.isNotBlank()

    private val commonName: String
        get() = when (Lang.current) {
            Language.DE -> german
            Language.TR -> turkish.ifBlank { english.replaceFirstChar { it.uppercase() } }
            else -> english.replaceFirstChar { it.uppercase() }
        }

    val allergyTexts: List<String>
        get() = allergy.mapNotNull {
            when (it) {
                'p' -> tr("Allergy: its pollen can trigger hay fever or asthma.")
                's' -> tr(
                    "Allergy: stings can cause a severe allergic reaction. With a swollen face, trouble breathing or dizziness, call the emergency number at once.")
                'c' -> tr("Skin: touching it can cause a rash, irritation or an allergy.")
                'u' -> tr(
                    "Skin: its sap together with sunlight can cause burn-like blisters. Wash it off and keep the skin out of the sun.")
                'h' -> tr("Allergy: the fine hairs of the caterpillars can irritate skin, eyes and airways.")
                'f' -> tr("Allergy: known to cause food allergies.")
                else -> null
            }
        }

    val groupLabel: String get() = tr(GROUP_EN[group] ?: group)

    val dangerText: String
        get() = localized(danger, dangerEn.ifBlank { danger }).let { t ->
            val first = t.take(1)
            (if (first == "i" && Lang.current == Language.TR) "İ" else first.uppercase()) + t.drop(1)
        }

    enum class Severity { NONE, HARMFUL, DEADLY }

    /** How serious the warning is. «highly poisonous» counts as life-threatening. */
    val severity: Severity by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val d = dangerEn.ifBlank { danger }.lowercase()
        when {
            d.isBlank() -> Severity.NONE
            DEADLY.any { d.contains(it) } -> Severity.DEADLY
            else -> Severity.HARMFUL
        }
    }

    val edibleRisk: Boolean get() = group == "Pflanze" || group == "Pilz"

    /** Animal (everything except plants and fungi) */
    val isAnimal: Boolean get() = !edibleRisk

    companion object {
        private val DEADLY = listOf("deadly", "extremely poisonous", "highly poisonous", "life-threaten", "kidney", "tödlich")

        private val GROUP_EN = mapOf(
            "Pflanze" to "Plant", "Pilz" to "Fungus", "Vogel" to "Bird", "Säugetier" to "Mammal", "Reptil" to "Reptile",
            "Amphibie" to "Amphibian", "Insekt" to "Insect", "Spinnentier" to "Arachnid", "Weichtier" to "Mollusc", "Fisch" to "Fish",
            "Meerestier" to "Marine animal",
        )
    }
}

data class SpeciesHit(val species: Species, val probability: Float, val similarity: Float)

data class Ranking(
    val hits: List<SpeciesHit>,
    val bestSimilarity: Float,
    /** Country whose species were preferred (for display) */
    val region: String? = null,
    /** Most likely genus and its probability, added up over all species */
    val genus: String = "",
    val genusProbability: Float = 0f,
    /** Dangerous species that are possible – also those not among the suggestions shown */
    val risks: List<SpeciesHit> = emptyList(),
    val lifeFrom: Float = LIFE_FROM,
    /** Lite: knows no animals and would otherwise name a plant for an animal */
    val plantsOnly: Boolean = false,
) {
    val noLife: Boolean get() = bestSimilarity < lifeFrom
    val severity: Species.Severity get() = risks.maxOfOrNull { it.species.severity } ?: Species.Severity.NONE

    enum class Level { SURE, POSSIBLE, UNKNOWN }

    /**
     * Three honest results. Measured (benchmark/v3): below 50 % the species was right in only 34 % of photos, the genus in 56 %;
     * from 95 % the species was right in 97 %, the genus in 99 %.
     */
    val level: Level
        get() {
            val p = top?.probability ?: 0f
            return if (plantsOnly && noLife) Level.UNKNOWN else if (p >= SURE_FROM) Level.SURE else if (p >= POSSIBLE_FROM) Level.POSSIBLE else Level.UNKNOWN
        }

    val top: SpeciesHit? get() = hits.firstOrNull()

    /** No clear result: blurry, not a living thing, or a species the model does not know. */
    val unclear: Boolean get() = (top?.probability ?: 0f) < UNCLEAR_BELOW

    val verdict: String
        get() = when (level) {
            Level.SURE -> tr("Quite sure")
            Level.POSSIBLE -> tr("Likely")
            Level.UNKNOWN -> tr("I do not know")
        }

    companion object {
        const val UNCLEAR_BELOW = 0.25f
        const val SURE_FROM = 0.95f

        /** Below this there is probably no living thing in the photo: 99.5 % of real finds are above it (benchmark/9_photo_quality.py) */
        const val LIFE_FROM = 0.69f
        const val POSSIBLE_FROM = 0.5f

        /** Name the genus only if it is likely itself */
        const val GENUS_FROM = 0.6f
    }
}

/** What belongs to a model and was measured with it (benchmark/v3): stored in the species table. */
class Tuning(
    val logitScale: Float = SpeciesTable.LOGIT_SCALE,
    val priorWeight: Float = SpeciesTable.PRIOR_WEIGHT,
    /** Factor on the bonus for species of the country */
    val bonusWeight: Float = 1f,
    /** siehe [Ranking.LIFE_FROM] */
    val lifeFrom: Float = Ranking.LIFE_FROM,
)

/**
 * The species table with one vector per species (worldwide, from iNaturalist). A photo is compared with all species; species
 * observed often get a small head start, simply because people meet them more often.
 */
class SpeciesTable private constructor(
    val size: Int,
    val dim: Int,
    private val scale: FloatArray,
    private val prior: FloatArray,
    /** int8 vectors, one row per species. On the phone memory-mapped from the file (no Java heap). */
    private val data: java.nio.ByteBuffer,
    val species: List<Species>,
    val tuning: Tuning = Tuning(),
) {
    private val plantsOnly = species.none { it.isAnimal }

    /** Probability per row; [sims] receives the similarities */
    private fun probabilities(embedding: FloatArray, priorWeight: Float, bonus: FloatArray?, sims: FloatArray): DoubleArray {
        require(embedding.size == dim)
        var norm = 0f
        for (v in embedding) norm += v * v
        norm = sqrt(norm).coerceAtLeast(1e-6f)
        val e = FloatArray(dim) { embedding[it] / norm }
        val p = DoubleArray(size)
        var best = Double.NEGATIVE_INFINITY
        val row = ByteArray(dim)
        val buf = data.duplicate()
        buf.position(0)
        for (i in 0 until size) {
            buf.get(row)
            var acc = 0f
            for (k in 0 until dim) acc += row[k] * e[k]
            val sim = acc * scale[i]
            sims[i] = sim
            val l = (tuning.logitScale * sim + priorWeight * prior[i] + (bonus?.get(species[i].index) ?: 0f) * tuning.bonusWeight).toDouble()
            p[i] = l
            if (l > best) best = l
        }
        var sum = 0.0
        for (i in 0 until size) {
            p[i] = exp(p[i] - best)
            sum += p[i]
        }
        for (i in 0 until size) p[i] /= sum
        return p
    }

    /**
     * [bonus]: bonus per species of the whole list ([Species.index]), e.g. for species that occur in the photo's country
     * (siehe [Atlas.locationBonus]).
     * [plants]: more exact table for plants and fungi. This table then only decides how likely the photo
     * shows a plant or fungus at all; which one is decided by [plants]. So the animals stay unchanged.
     */
    fun rank(embedding: FloatArray, topK: Int = 5, priorWeight: Float = tuning.priorWeight, bonus: FloatArray? = null, plants: SpeciesTable? = null): Ranking {
        val sims = FloatArray(size)
        val p = probabilities(embedding, priorWeight, bonus, sims)
        val bestSim = sims.max()
        if (plants != null) {
            val own = FloatArray(plants.size)
            val q = plants.probabilities(embedding, plants.tuning.priorWeight, bonus, own)
            var mass = 0.0
            for (s in plants.species) mass += p[s.index]
            for (i in q.indices) p[plants.species[i].index] = mass * q[i]
        }

        // pick the best ones: more than are shown, for the warnings
        val depth = maxOf(topK, RISK_DEPTH)
        val idx = IntArray(depth) { -1 }
        for (i in 0 until size) {
            var pos = depth
            while (pos > 0 && (idx[pos - 1] < 0 || p[idx[pos - 1]] < p[i])) pos--
            if (pos < depth) {
                for (k in depth - 1 downTo pos + 1) idx[k] = idx[k - 1]
                idx[pos] = i
            }
        }
        val all = idx.filter { it >= 0 }.map { i -> SpeciesHit(species[i], p[i].toFloat(), sims[i]) }
        // Genus: add up the probabilities of all species (skip negligible ones)
        val genera = HashMap<String, Double>()
        for (i in 0 until size) if (p[i] > 1e-6) genera.merge(species[i].scientific.substringBefore(' '), p[i], Double::plus)
        val g = genera.maxByOrNull { it.value }
        val hits = all.take(topK)
        val risks = all.filterIndexed { i, h -> isRisk(i, h) }
        return Ranking(hits, bestSim, risks = risks, genus = g?.key.orEmpty(), genusProbability = g?.value?.toFloat() ?: 0f, lifeFrom = tuning.lifeFrom, plantsOnly = plantsOnly)
    }

    fun byName(scientific: String): Species? = species.firstOrNull { it.scientific == scientific }

    companion object {
        const val LOGIT_SCALE = 90f
        const val PRIOR_WEIGHT = 0.4f

        /** How many candidates are checked for danger */
        const val RISK_DEPTH = 20

        /** Warn from this probability on. Chosen and tested in benchmark/8_warning_levels.py. */
        const val RISK_DEADLY = 0.002f
        const val RISK_HARMFUL = 0.01f

        fun isRisk(rank: Int, h: SpeciesHit): Boolean = when (h.species.severity) {
            Species.Severity.NONE -> false
            Species.Severity.DEADLY -> rank == 0 || h.probability >= RISK_DEADLY
            Species.Severity.HARMFUL -> rank == 0 || h.probability >= RISK_HARMFUL
        }

        fun read(emb: InputStream, tsv: BufferedReader): SpeciesTable =
            read(ByteBuffer.wrap(emb.readBytes()), tsv)

        /**
         * Version 1: one row per species of the list. Version 2: own values ([Tuning]) and only part of the species,
         * then their places in the species list come before the vectors.
         *
         * From a buffer, e.g. the memory-mapped file (FileChannel.map) – the vectors are not copied. */
        fun read(emb: ByteBuffer, tsv: BufferedReader): SpeciesTable {
            val hb = emb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val head = ByteArray(4)
            hb.get(head)
            require(String(head, Charsets.US_ASCII) == "RKEM") { "Invalid species list" }
            val version = hb.int
            val n = hb.int
            val d = hb.int
            require(version in 1..2 && n > 0 && d > 0)
            val tuning = if (version == 1) Tuning() else Tuning(hb.float, hb.float, hb.float, hb.float)
            val place = if (version == 1) null else IntArray(n).also {
                hb.asIntBuffer().get(it)
                hb.position(hb.position() + 4 * n)
            }
            val scale = FloatArray(n)
            val prior = FloatArray(n)
            hb.asFloatBuffer().get(scale)
            hb.position(hb.position() + 4 * n)
            hb.asFloatBuffer().get(prior)
            hb.position(hb.position() + 4 * n)
            val data = hb.slice()
            require(data.remaining() >= n * d) { "Species list is incomplete" }

            val all = readList(tsv)
            val list = place?.map { all[it] } ?: all
            require(list.size == n) { "Species list does not match (${list.size} instead of $n)" }
            return SpeciesTable(n, d, scale, prior, data, list, tuning)
        }

        /** Only the list of names (without the large image vectors), e.g. for the species list of a country. */
        fun readList(tsv: BufferedReader): List<Species> {
            val list = ArrayList<Species>(43_000)
            tsv.forEachLine { line ->
                if (line.isBlank()) return@forEachLine
                val c = line.split('\t')
                list += Species(
                    scientific = c[0],
                    german = c.getOrElse(1) { "" },
                    english = c.getOrElse(2) { "" },
                    group = c.getOrElse(3) { "" },
                    inatId = c.getOrElse(4) { "0" }.toLongOrNull() ?: 0,
                    danger = c.getOrElse(5) { "" },
                    dangerEn = c.getOrElse(6) { "" },
                    index = list.size,
                    turkish = c.getOrElse(7) { "" },
                    edible = c.getOrElse(8) { "" } == "e",
                    inedible = c.getOrElse(8) { "" } == "x",
                    allergy = c.getOrElse(9) { "" },
                )
            }
            return list
        }
    }
}

/** Names under which there may be a Wikipedia article about the species – the scientific one first. */
fun speciesNames(s: Species, english: Boolean): List<String> =
    if (english) listOfNotNull(
        s.scientific, s.turkish.takeIf { it.isNotBlank() && Lang.current == Language.TR }, s.english.replaceFirstChar { it.uppercase() },
    ) else listOf(s.scientific, s.german)
