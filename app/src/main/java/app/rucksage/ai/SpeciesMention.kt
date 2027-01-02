package app.rucksage.ai

import app.rucksage.nature.Species

/** Finds a species named in a question, by scientific or common name («Is the death cap dangerous?»). Pure Kotlin. */
object SpeciesMention {
    /** Names that are also everyday words and would match by accident */
    private val everyday = setOf(
        "comma", "ruff", "kite", "swift", "crane", "ray", "sole", "perch", "pike", "skate", "drone fly", "robin", "ling", "honesty", "thrift", "rush", "sage", "flag", "smoke", "ghost", "fire", "earth", "water", "stone", "map",
        "angel", "sponge", "anchor", "bat", "seal", "heather", "iris", "daisy", "ivy", "may", "box", "ash", "elder", "fan", "moon", "monarch", "painted lady", "mal", "karte", "admiral", "kaiser", "distel", "gras", "ot", "çam", "at",
        "fish", "bird", "plant", "tree", "flower", "mushroom", "snake", "pilz", "baum", "blume", "schlange", "mantar", "bitki", "ağaç", "çiçek", "yılan", "kuş", "balık",
    )

    private fun fold(s: String) = EmergencyGuide.fold(s).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    fun find(question: String, species: List<Species>): Species? {
        val words = fold(question).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val grams = HashSet<String>()
        for (i in words.indices) for (n in 1..5) {
            if (i + n > words.size) break
            val g = words.subList(i, i + n).joinToString(" ")
            if (g.length < 4 || g in everyday) continue
            grams += g
            // simple plural and case endings: «death caps», «Fliegenpilze», «Fliegenpilzes»
            for (e in listOf("s", "es", "e", "en", "n")) if (g.endsWith(e) && g.length - e.length >= 5) grams += g.dropLast(e.length)
        }
        var best: Species? = null
        var bestLength = 0
        for (s in species) for (name in arrayOf(s.scientific, s.german, s.english, s.turkish)) {
            if (name.length <= bestLength || name.length < 4) continue
            // cheap test first: this runs over every species
            val f = name.lowercase().replace("i\u0307", "i").replace('ı', 'i').let { if (it.any { c -> !c.isLetterOrDigit() && c != ' ' }) fold(it) else it }
            if (f in grams) {
                best = s
                bestLength = name.length
            }
        }
        return best
    }
}
