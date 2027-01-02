package app.rucksage.ai

/** One chapter of the built-in emergency handbook. */
data class GuideEntry(
    val title: String,
    val keywords: List<String>,
    val text: String,
    /** Matching Wikipedia articles as an addition */
    val wikiTitles: List<String> = emptyList(),
)

/**
 * Built-in emergency handbook (assets/notfall/, German, English and Turkish): short, checked texts about fire, water,
 * emergency calls, first aid etc. The AI gets the matching chapter as a source, so it does not have to guess
 * on these subjects – also without Wikipedia. Pure Kotlin.
 */
object EmergencyGuide {
    fun parse(src: String): List<GuideEntry> {
        val out = mutableListOf<GuideEntry>()
        var title: String? = null
        var keywords = emptyList<String>()
        var wiki = emptyList<String>()
        val body = StringBuilder()
        fun flush() {
            title?.let { out += GuideEntry(it, keywords, body.toString().trim(), wiki) }
            body.setLength(0)
            keywords = emptyList()
            wiki = emptyList()
        }
        for (line in src.lines()) {
            when {
                line.startsWith("# ") -> {
                    flush()
                    title = line.removePrefix("# ").trim()
                }
                line.startsWith("Stichwörter:") || line.startsWith("Keywords:") || line.startsWith("Anahtar kelimeler:") ->
                    keywords = line.substringAfter(':').split(',').map { fold(it.trim()) }.filter { it.isNotEmpty() }
                line.startsWith("Wikipedia:") ->
                    wiki = line.removePrefix("Wikipedia:").split(',').map { it.trim() }.filter { it.isNotEmpty() }
                else -> body.append(line).append('\n')
            }
        }
        flush()
        return out
    }

    /** Lower case; Turkish forms of i made equal («Isırdı», «İlk»), otherwise the keywords do not match */
    internal fun fold(s: String): String = s.lowercase().replace("i\u0307", "i").replace('ı', 'i')

    private fun words(text: String): List<String> =
        fold(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /** Points for how well a chapter fits the question (0 = not at all). */
    fun score(entry: GuideEntry, question: String): Int {
        val ws = words(question)
        val q = fold(question)
        var score = 0
        for (k in entry.keywords) {
            score += when {
                k.contains(' ') -> if (q.contains(k)) 3 else 0
                ws.any { it == k } -> 3
                // compound words: «Feuermachen», «Bachwasser»
                k.length >= 4 && ws.any { it.length > k.length && (it.startsWith(k) || it.endsWith(k)) } -> 2
                else -> 0
            }
        }
        return score
    }

    private val vague = setOf("batterie", "battery", "drinking", "magnifying", "friction", "sparks")

    /** Is the question really about this chapter? Two keywords, or one long one: «battery» alone is not about making fire. */
    fun isClear(entry: GuideEntry, question: String): Boolean {
        val ws = words(question)
        return score(entry, question) >= 5 || entry.keywords.any { k -> k.length >= 8 && k !in vague && !k.contains(' ') && ws.any { it == k } }
    }

    /** The best matching chapters, best first. */
    fun match(entries: List<GuideEntry>, question: String, max: Int = 2): List<GuideEntry> {
        val scored = entries.map { it to score(it, question) }.filter { it.second >= 3 }.sortedByDescending { it.second }
        if (scored.isEmpty()) return emptyList()
        val best = scored.first().second
        return scored.filter { it.second * 4 >= best * 3 }.take(max).map { it.first }
    }
}
