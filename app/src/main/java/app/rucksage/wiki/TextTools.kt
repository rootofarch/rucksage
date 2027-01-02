package app.rucksage.wiki

/** Helpers that prepare Wikipedia articles for the AI. Pure Kotlin, without Android. */
object TextTools {

    private val dropBlocks = listOf("head", "script", "style", "table", "figure", "sup", "math", "noscript", "nav", "footer")
        .map { Regex("<$it\\b[^>]*>.*?</$it>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)) }
    private val comments = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val breaks = Regex("<(br|/p|/h[1-6]|/li|/div|/section|/dd|/dt)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val headings = Regex("<h[1-6]\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val tags = Regex("<[^>]+>")
    private val spaces = Regex("[ \\t\\u00A0]+")
    private val manyNewlines = Regex("\\n\\s*\\n+")
    private val refMarks = Regex("\\[(\\d+|Anm\\.? \\d+|note \\d+|citation needed|Bearbeiten|edit)]", RegexOption.IGNORE_CASE)

    /** Turns HTML into plain text and cuts it to about [maxChars] characters. */
    fun htmlToText(html: String, maxChars: Int): String {
        var s = html
        // Use only the content area if there is one
        val bodyStart = s.indexOf("<body", ignoreCase = true)
        if (bodyStart >= 0) s = s.substring(bodyStart)
        s = comments.replace(s, " ")
        for (re in dropBlocks) s = re.replace(s, " ")
        s = headings.replace(s, "\n")
        s = breaks.replace(s, "\n")
        s = tags.replace(s, "")
        s = KiwixCatalog.unescape(s)
        s = refMarks.replace(s, "")
        s = spaces.replace(s, " ")
        // Short lines without punctuation are mostly infobox labels, menus etc.
        s = s.lines().map { it.trim() }.filter { isProse(it) }.joinToString("\n")
        s = manyNewlines.replace(s, "\n").trim()
        return truncate(s, maxChars)
    }

    private fun isProse(line: String): Boolean {
        if (line.isEmpty()) return false
        val words = line.split(' ').count { it.isNotBlank() }
        val endsLikeSentence = line.last() in ".!?:;)»\"“"
        return words >= 8 || (words >= 3 && endsLikeSentence)
    }

    /** Cuts at the end of a sentence. */
    fun truncate(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val cut = text.substring(0, maxChars)
        val lastStop = maxOf(cut.lastIndexOf(". "), cut.lastIndexOf(".\n"), cut.lastIndexOf("! "), cut.lastIndexOf("? "))
        return if (lastStop > maxChars / 2) cut.substring(0, lastStop + 1) else "$cut …"
    }

    private val stopwords = setOf(
        // Deutsch
        "der", "die", "das", "den", "dem", "des", "ein", "eine", "einer", "eines", "einem", "einen",
        "und", "oder", "aber", "ist", "sind", "war", "waren", "wird", "werden", "wurde", "wurden", "hat", "haben", "hatte",
        "wie", "was", "wer", "wo", "wann", "warum", "wieso", "weshalb", "welche", "welcher", "welches", "wieviel", "viele",
        "kann", "können", "konnte", "muss", "müssen", "soll", "sollte", "darf", "man", "ich", "du", "er", "sie", "es", "wir", "ihr",
        "mir", "mich", "dir", "dich", "sich", "uns", "euch", "mein", "meine", "dein", "deine", "sein", "seine",
        "mit", "von", "vom", "zu", "zum", "zur", "für", "auf", "aus", "bei", "nach", "über", "unter", "vor", "an", "am", "im", "in",
        "um", "durch", "gegen", "ohne", "bis", "als", "auch", "noch", "nur", "so", "sehr", "mehr", "nicht", "kein", "keine",
        "dass", "wenn", "ob", "denn", "doch", "mal", "gibt", "gib", "erkläre", "erklär", "erzähl", "erzähle", "sag", "sage", "bitte",
        "ungefähr", "etwa", "genau", "eigentlich", "heute", "jetzt", "hier", "dort", "da", "dann", "diese", "dieser", "dieses",
        // Conversation words that appear in questions to the AI but say nothing about the subject
        "kannst", "könntest", "könnte", "hilf", "helfen", "hilfst", "habe", "hast", "hätte", "habt", "geben", "gibst", "gebe",
        "machen", "mache", "machst", "macht", "mach", "brauche", "brauchst", "brauchen", "möchte", "möchtest", "will", "willst",
        "wollen", "sonstiges", "sonst", "etwas", "irgendwie", "irgendwas", "anleitung", "anleitungen", "tipps", "tipp",
        "schritt", "schritte", "zeigen", "zeig", "zeige", "weiss", "weißt", "wissen", "weiß", "bekomme", "bekommen", "einfach",
        "richtig", "gut", "besten", "beste", "sollen", "tun", "tue", "nun", "wieder", "immer", "alles", "alle", "meinem", "meinen",
        // Englisch
        "the", "a", "an", "and", "or", "but", "is", "are", "was", "were", "be", "been", "has", "have", "had", "do", "does", "did",
        "what", "who", "where", "when", "why", "how", "which", "many", "much", "can", "could", "should", "would", "will",
        "of", "to", "in", "on", "at", "for", "with", "from", "by", "about", "into", "it", "its", "this", "that", "these", "those",
        "i", "you", "he", "she", "we", "they", "me", "my", "your", "please", "tell", "explain", "there", "not", "no",
        "if", "then", "than", "so", "just", "also", "still", "again", "all", "any", "some", "our", "us", "him", "her", "them",
        "their", "his", "am", "really", "very", "now", "here", "today", "make", "making", "need", "want", "give", "show",
        "help", "get", "use", "using", "know", "best", "way", "ways", "guide", "instructions", "step", "steps", "tips", "tip",
        "something", "anything", "possible", "good", "right", "doing", "done", "without", "kind", "sort", "thing", "things",
    )

    /** Extracts the most important search words from a question. */
    fun keywords(question: String, max: Int = 6): List<String> {
        val words = question.split(Regex("[^\\p{L}\\p{N}-]+"))
            .map { it.trim('-') }
            .filter { it.isNotBlank() }
        val result = LinkedHashSet<String>()
        for (w in words) {
            val lw = w.lowercase()
            if (lw in stopwords) continue
            if (lw.length < 3 && !lw.any { it.isDigit() }) continue
            result += w
        }
        return result.take(max)
    }

    /** Possible article titles from the question, e.g. «feuerzeug» → «Feuerzeug». */
    fun titleCandidates(question: String): List<String> =
        keywords(question).filter { it.length >= 5 }.map { w -> w.replaceFirstChar { it.uppercase() } }

    /** Does a full-text hit fit the question? The title must contain one of the search words. */
    fun titleMatches(title: String, question: String): Boolean {
        val t = title.lowercase()
        return keywords(question).any { it.length >= 4 && t.contains(it.lowercase()) }
    }

    /** Disambiguation pages («Unterkühlung bezeichnet: …») do not help the AI. */
    fun isDisambiguation(html: String): Boolean {
        val body = html.indexOf("<body", ignoreCase = true).let { if (it < 0) 0 else it }
        val head = html.substring(body, minOf(html.length, body + 4000))
        return disambiguation.containsMatchIn(head)
    }

    private val disambiguation = Regex("\\b(bezeichnet|steht für|may refer to|refers to)\\s*(</[a-z]+>\\s*)?:")

    /** Search queries from exact to rough, in case the exact one finds nothing. */
    fun queryVariants(question: String): List<String> {
        val kw = keywords(question)
        if (kw.isEmpty()) return listOf(question.trim()).filter { it.isNotEmpty() }
        val variants = LinkedHashSet<String>()
        variants += kw.joinToString(" ")
        // Proper names (capitalised) first, otherwise the longest words
        val important = kw.sortedWith(compareByDescending<String> { it.first().isUpperCase() }.thenByDescending { it.length })
        if (kw.size > 2) variants += important.take(2).joinToString(" ")
        variants += important.first()
        // The search joins all words with AND. Compound words (e.g. "Bienenstich")
        // are often found only through the start of the word: "Bienen*"
        for (w in important.take(2)) {
            if (w.length >= 8 && w.none { it.isDigit() }) {
                variants += w.take(maxOf(5, (w.length * 0.55).toInt())) + "*"
            }
        }
        return variants.toList()
    }

    /** Removes "thinking" sections in case a model prints them anyway. */
    fun stripThinking(raw: String): String {
        var s = raw
        while (true) {
            val start = s.indexOf("<think>")
            if (start < 0) break
            val end = s.indexOf("</think>", start)
            s = if (end < 0) s.substring(0, start) else s.substring(0, start) + s.substring(end + "</think>".length)
        }
        return s.replace("</think>", "").trimStart()
    }
}
