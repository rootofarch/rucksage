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

    /** «lion's mane» must not become «lion» */
    private fun fold(s: String) = EmergencyGuide.fold(s).replace(Regex("['’]s(?![\\p{L}])"), "ss").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** [species]: the one named. [partly]: only part of a name fits («Steinpilz», «chanterelle»), possibly of several species. [deadly]: a deadly one among them. */
    class Result(val species: Species?, val partly: Boolean, val deadly: Species? = null)

    fun find(question: String, species: List<Species>): Result {
        val words = fold(question).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return Result(null, false)
        val joined = words.joinToString(" ")
        val grams = HashSet<String>()
        val singles = HashSet<String>()
        for (i in words.indices) for (n in 1..5) {
            if (i + n > words.size) break
            val g = words.subList(i, i + n).joinToString(" ")
            if (g.length < 4 || g in everyday) continue
            // simple plural and case endings: «death caps», «Fliegenpilze», «Fliegenpilzes»
            val forms = listOf(g) + listOf("s", "es", "e", "en", "n").filter { g.endsWith(it) && g.length - it.length >= 5 }.map { g.dropLast(it.length) }
            grams += forms
            if (n == 1) singles += forms.filter { it.length >= 6 }
            // «death cap» is «Deathcap» in the list
            if (n == 2) grams += forms.map { it.replace(" ", "") }.filter { it.length >= 7 }
        }
        var best: Species? = null
        var bestLength = 0
        var part: Species? = null
        var parts = 0
        var deadly: Species? = null
        for (s in species) {
            var partHit = false
            var plain = false
            for (k in 0..3) {
                val name = when (k) { 0 -> s.scientific; 1 -> s.german; 2 -> s.english; else -> s.turkish }
                if (name.length < 4) continue
                // cheap folding first: this runs over every species
                var f = name.lowercase().replace("i\u0307", "i").replace('ı', 'i')
                if (f.any { c -> !c.isLetterOrDigit() && c != ' ' }) f = fold(f)
                if (name.length > bestLength && (f in grams || k == 3 && f.endsWith(" mantari") && f.removeSuffix(" mantari") in grams)) {
                    // «istiridye mantarı» is a mushroom, not the oyster
                    if (k == 3 && s.group != "Pilz" && "$f mantar" in joined) continue
                    best = s
                    bestLength = name.length
                }
                // part of a name: the last word of a German or English one («King Bolete»), the first of a Turkish one
                if (k == 0) continue
                val word = if (k == 3) f.substringBefore(' ') else f.substringAfterLast(' ')
                if (word.length < f.length && word in singles) {
                    partHit = true
                    // «Gemeiner Steinpilz» is the Steinpilz; «Ruby Porcini» is not the porcini
                    if (k != 3 && ordinary.matches(f.substringBeforeLast(' '))) plain = true
                }
            }
            if (partHit) {
                parts++
                if (plain && part == null) part = s
                if (deadly == null && s.severity == Species.Severity.DEADLY) deadly = s
            }
        }
        best?.let { return Result(it, false) }
        // words such as «spider» end hundreds of names and say nothing about one species
        return Result(part, parts in 1..MANY, deadly.takeIf { parts in 1..MANY })
    }

    private const val MANY = 40
    private val ordinary = Regex("gemeiner?|gemeines|gewöhnlicher?|gewöhnliches|echter?|echtes|europäischer?|european|eurasian|true")
}
