package app.rucksage.ai

/** Small models sometimes say the same thing over and over. Pure Kotlin. */
object Repetition {
    private val end = Regex("(?<=[.!?。！？।؟])\\s+|\\n+")
    private val notLetters = Regex("[^\\p{L}]+")

    /** Length up to which the text is fresh, or -1 if it does not go in circles. A sentence may come twice, not three times. */
    fun cutAt(text: CharSequence): Int {
        val seen = HashMap<String, Int>()
        val starts = HashMap<String, Int>()
        var pos = 0
        for (m in end.findAll(text) + sequenceOf(null)) {
            // the last piece may still grow while the model writes
            val stop = m?.range?.first ?: break
            val key = notLetters.replace(text.substring(pos, stop).lowercase(), " ").trim()
            if (key.length >= 12) {
                val n = (seen[key] ?: 0) + 1
                seen[key] = n
                if (n >= 3) return pos
                // «Do not eat them while …» again and again
                val words = key.split(' ')
                if (words.size >= 4) {
                    val start = words.take(3).joinToString(" ")
                    val m3 = (starts[start] ?: 0) + 1
                    starts[start] = m3
                    if (m3 >= 6) return pos
                }
            }
            pos = m.range.last + 1
        }
        return -1
    }

    /** The text without the circles: every sentence that already came is dropped once it came three times. */
    fun clean(text: String): String {
        val cut = cutAt(text + "\n")
        if (cut < 0) return text
        val seen = HashSet<String>()
        return text.substring(0, cut).split(Regex("(?<=\\n)")).filter { line ->
            val key = notLetters.replace(line.lowercase(), " ").trim()
            key.length < 12 || seen.add(key)
        }.joinToString("").trim()
    }
}
