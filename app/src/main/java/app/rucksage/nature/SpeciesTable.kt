package app.rucksage.nature

import app.rucksage.core.Lang
import app.rucksage.core.Language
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
    val danger: String,     // kurzer Warnhinweis, leer wenn keiner bekannt
    val dangerEn: String = "",
    /** Position in der Artenliste (für die Verbreitung) */
    val index: Int = -1,
    val turkish: String = "",
    /** In Nachschlagewerken als essbar geführt (nie zusammen mit einem Warnhinweis). Nur mit Einschränkung anzeigen. */
    val edible: Boolean = false,
    /** Als ungeniessbar oder heikel geführt */
    val inedible: Boolean = false,
    /** Allergie und Haut: p Pollen, s Stich, c Kontakt, u Saft und Sonne, h Haare, f Nahrungsmittel */
    val allergy: String = "",
) {
    /** Name in der gewählten Sprache, sonst der wissenschaftliche */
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
                'p' -> tr("Allergie: Die Pollen können Heuschnupfen oder Asthma auslösen.", "Allergy: its pollen can trigger hay fever or asthma.")
                's' -> tr("Allergie: Stiche können eine schwere allergische Reaktion auslösen. Bei geschwollenem Gesicht, Atemnot oder Schwindel sofort den Notruf wählen.",
                    "Allergy: stings can cause a severe allergic reaction. With a swollen face, trouble breathing or dizziness, call the emergency number at once.")
                'c' -> tr("Haut: Berühren kann Ausschlag, Reizung oder eine Allergie auslösen.", "Skin: touching it can cause a rash, irritation or an allergy.")
                'u' -> tr("Haut: Der Saft kann zusammen mit Sonnenlicht Blasen wie bei einer Verbrennung verursachen. Abwaschen und die Stelle vor Sonne schützen.",
                    "Skin: its sap together with sunlight can cause burn-like blisters. Wash it off and keep the skin out of the sun.")
                'h' -> tr("Allergie: Die feinen Haare der Raupen können Haut, Augen und Atemwege reizen.", "Allergy: the fine hairs of the caterpillars can irritate skin, eyes and airways.")
                'f' -> tr("Allergie: als Auslöser von Nahrungsmittelallergien bekannt.", "Allergy: known to cause food allergies.")
                else -> null
            }
        }

    val groupLabel: String get() = tr(group, GROUP_EN[group] ?: group)

    val dangerText: String get() = tr(danger, dangerEn.ifBlank { danger })

    val edibleRisk: Boolean get() = group == "Pflanze" || group == "Pilz"

    /** Tier (alles ausser Pflanzen und Pilzen) */
    val isAnimal: Boolean get() = !edibleRisk

    companion object {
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
    /** Land, dessen Arten bevorzugt wurden (Anzeige) */
    val region: String? = null,
    /** Wahrscheinlichste Gattung und ihre Wahrscheinlichkeit, über alle Arten zusammengezählt */
    val genus: String = "",
    val genusProbability: Float = 0f,
) {
    enum class Level { SURE, POSSIBLE, UNKNOWN }

    /**
     * Drei ehrliche Ergebnisse. Messung (762 Fotos, benchmark/): unter 50 % stimmte die Art nur bei 27 %,
     * die Gattung bei 54 % der Fotos; ab 85 % stimmte die Art bei 95 %.
     */
    val level: Level
        get() {
            val p = top?.probability ?: 0f
            return if (p >= SURE_FROM) Level.SURE else if (p >= POSSIBLE_FROM) Level.POSSIBLE else Level.UNKNOWN
        }

    val top: SpeciesHit? get() = hits.firstOrNull()

    /** Kein eindeutiges Ergebnis: unscharf, kein Lebewesen oder eine Art, die das Modell nicht kennt. */
    val unclear: Boolean get() = (top?.probability ?: 0f) < UNCLEAR_BELOW

    val verdict: String
        get() = when (level) {
            Level.SURE -> tr("Ziemlich sicher", "Quite sure")
            Level.POSSIBLE -> tr("Wahrscheinlich", "Likely")
            Level.UNKNOWN -> tr("Ich weiss es nicht", "I do not know")
        }

    companion object {
        const val UNCLEAR_BELOW = 0.25f
        const val SURE_FROM = 0.85f
        const val POSSIBLE_FROM = 0.5f

        /** Gattung nur nennen, wenn sie selbst wahrscheinlich ist */
        const val GENUS_FROM = 0.6f
    }
}

/**
 * Die Artenliste mit den vorberechneten Text-Embeddings von BioCLIP 2 (rund 90 000 Arten weltweit,
 * aus iNaturalist). Ein Foto wird mit allen Arten verglichen; häufig beobachtete
 * Arten bekommen dabei einen kleinen Vorsprung, weil man ihnen schlicht öfter begegnet.
 */
class SpeciesTable private constructor(
    val size: Int,
    val dim: Int,
    private val scale: FloatArray,
    private val prior: FloatArray,
    /** int8-Vektoren, eine Zeile pro Art. Auf dem Handy direkt aus der App-Datei eingeblendet (kein Speicher im Java-Heap). */
    private val data: java.nio.ByteBuffer,
    val species: List<Species>,
) {
    /**
     * [bonus]: Zuschlag je Art, z.B. für Arten, die im Land des Fotos vorkommen (siehe [Atlas.locationBonus]).
     */
    fun rank(embedding: FloatArray, topK: Int = 5, priorWeight: Float = PRIOR_WEIGHT, bonus: FloatArray? = null): Ranking {
        require(embedding.size == dim)
        var norm = 0f
        for (v in embedding) norm += v * v
        norm = sqrt(norm).coerceAtLeast(1e-6f)
        val e = FloatArray(dim) { embedding[it] / norm }

        val logits = FloatArray(size)
        val sims = FloatArray(size)
        var best = Float.NEGATIVE_INFINITY
        var bestSim = -1f
        val row = ByteArray(dim)
        val buf = data.duplicate()
        buf.position(0)
        for (i in 0 until size) {
            buf.get(row)
            var acc = 0f
            for (k in 0 until dim) acc += row[k] * e[k]
            val sim = acc * scale[i]
            sims[i] = sim
            val l = LOGIT_SCALE * sim + priorWeight * prior[i] + (bonus?.get(i) ?: 0f)
            logits[i] = l
            if (l > best) best = l
            if (sim > bestSim) bestSim = sim
        }
        var sum = 0.0
        for (i in 0 until size) sum += exp((logits[i] - best).toDouble())

        // die besten topK heraussuchen
        val idx = IntArray(topK) { -1 }
        for (i in 0 until size) {
            val l = logits[i]
            var pos = topK
            while (pos > 0 && (idx[pos - 1] < 0 || logits[idx[pos - 1]] < l)) pos--
            if (pos < topK) {
                for (k in topK - 1 downTo pos + 1) idx[k] = idx[k - 1]
                idx[pos] = i
            }
        }
        val hits = idx.filter { it >= 0 }.map { i ->
            SpeciesHit(species[i], (exp((logits[i] - best).toDouble()) / sum).toFloat(), sims[i])
        }
        // Gattung: Wahrscheinlichkeiten aller Arten zusammenzählen (vernachlässigbare auslassen)
        val genera = HashMap<String, Double>()
        for (i in 0 until size) if (logits[i] > best - 14f) {
            genera.merge(species[i].scientific.substringBefore(' '), exp((logits[i] - best).toDouble()) / sum, Double::plus)
        }
        val g = genera.maxByOrNull { it.value }
        return Ranking(hits, bestSim, genus = g?.key.orEmpty(), genusProbability = g?.value?.toFloat() ?: 0f)
    }

    fun byName(scientific: String): Species? = species.firstOrNull { it.scientific == scientific }

    companion object {
        const val LOGIT_SCALE = 100f
        const val PRIOR_WEIGHT = 0.5f

        fun read(emb: InputStream, tsv: BufferedReader): SpeciesTable =
            read(ByteBuffer.wrap(emb.readBytes()), tsv)

        /** Aus einem Puffer, z.B. der eingeblendeten Datei (FileChannel.map) – die Vektoren werden nicht kopiert. */
        fun read(emb: ByteBuffer, tsv: BufferedReader): SpeciesTable {
            val hb = emb.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val head = ByteArray(4)
            hb.get(head)
            require(String(head, Charsets.US_ASCII) == "RKEM") { "Ungültige Artenliste" }
            val version = hb.int
            val n = hb.int
            val d = hb.int
            require(version == 1 && n > 0 && d > 0)
            val scale = FloatArray(n)
            val prior = FloatArray(n)
            hb.asFloatBuffer().get(scale)
            hb.position(hb.position() + 4 * n)
            hb.asFloatBuffer().get(prior)
            hb.position(hb.position() + 4 * n)
            val data = hb.slice()
            require(data.remaining() >= n * d) { "Artenliste ist unvollständig" }

            val list = readList(tsv)
            require(list.size == n) { "Artenliste passt nicht zusammen (${list.size} statt $n)" }
            return SpeciesTable(n, d, scale, prior, data, list)
        }

        /** Nur die Namensliste (ohne die grossen Bildvektoren), z.B. für die Artenliste eines Landes. */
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

/** Namen, unter denen ein Wikipedia-Artikel zur Art stehen kann – zuerst der wissenschaftliche. */
fun speciesNames(s: Species, english: Boolean): List<String> =
    if (english) listOfNotNull(
        s.scientific, s.turkish.takeIf { it.isNotBlank() && Lang.current == Language.TR }, s.english.replaceFirstChar { it.uppercase() },
    ) else listOf(s.scientific, s.german)
