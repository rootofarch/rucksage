package app.rucksage.ai

import app.rucksage.core.Lang
import app.rucksage.core.tr
import app.rucksage.wiki.RagSource
import app.rucksage.wiki.TextTools

/**
 * Builds the messages for the language model: instructions, conversation so far, excerpts from the sources and the
 * result of the species recognition. The model may only use the excerpts. Instructions are in English for every
 * language; the model answers in the language of the question. Pure Kotlin, so it can be tested without a phone.
 */
object PromptBuilder {
    fun guideBook() = tr("Notfall-Handbuch", "Emergency handbook")

    private fun isGuide(s: RagSource) = s.url.startsWith(GUIDE_URL_PREFIX)
    const val GUIDE_CHARS = 2400

    /**
     * Do not send earlier refusals again: small models then stick to their «no» even if the question was harmless.
     * The question that led to it is dropped too.
     */
    fun cleanHistory(history: List<ChatMessage>): List<ChatMessage> {
        val out = ArrayList<ChatMessage>(history.size)
        for (m in history) {
            if (m.role == Role.ASSISTANT && (m.fixed || isRefusal(m.text))) {
                if (out.lastOrNull()?.role == Role.USER) out.removeAt(out.size - 1)
                continue
            }
            out += m
        }
        return out
    }

    private val refusalMarkers = listOf(
        "ich kann dir keine", "ich kann ihnen keine", "ich kann dir nicht", "ich kann ihnen nicht",
        "kann ich dir nicht", "kann ich ihnen nicht", "kann ich nicht", "ich darf", "darf ich nicht",
        "nicht helfen", "keine anleitung", "keine anweisungen", "i can't", "i cannot", "i'm unable",
        "i am unable", "i won't", "i'm not able", "i am not able", "i'm sorry, but",
    )

    fun isRefusal(text: String): Boolean {
        val head = text.take(300).lowercase()
        return refusalMarkers.any { head.contains(it) }
    }

    /** Safety notes were already given in this conversation: do not repeat them with every follow-up question. */
    fun safetyGiven(history: List<ChatMessage>): Boolean =
        history.any {
            it.role == Role.ASSISTANT && (it.text.contains("sicherheit", ignoreCase = true) || it.text.contains("safety", ignoreCase = true) ||
                it.text.contains("güvenlik", ignoreCase = true))
        }

    fun withoutSafety(text: String): String =
        text.split("\n\n").filterNot { val t = it.trimStart(); t.startsWith("Sicherheit:") || t.startsWith("Safety:") || t.startsWith("Güvenlik:") }.joinToString("\n\n")

    /** Result of the species recognition as a hint for the language model */
    fun speciesHint(m: ChatMessage): String {
        if (m.image == null || (m.species.isEmpty() && !m.speciesUnclear)) return ""
        if (m.speciesUnclear || m.species.isEmpty()) {
            return "\n\n(Species recognition: no clear result. The species is unknown. Do not name one.)"
        }
        return buildString {
            append("\n\n(Result of species recognition by a specialised image model – it can be wrong:\n")
            m.species.filter { it.probability >= 0.03f }.take(3).forEachIndexed { i, h ->
                val s = h.species
                append(i + 1).append(". ").append(s.displayName)
                if (s.hasCommonName) append(" (").append(s.scientific).append(")")
                append(", ").append(s.groupLabel).append(" – ").append((h.probability * 100).toInt()).append(" %")
                if (s.danger.isNotBlank()) append(" – ").append(s.dangerText)
                append("\n")
            }
            append(")")
        }
    }

    fun build(
        history: List<ChatMessage>,
        current: ChatMessage,
        sources: List<RagSource>,
        chars: Int,
        withImage: Boolean,
        vision: Boolean,
    ): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val question = current.text
        val repeatSafety = !safetyGiven(history)
        var system = SYSTEM
        if (Lang.current != app.rucksage.core.Language.EN) system += " The person uses the app in ${languageName()}."
        system += if (repeatSafety) WARN_ONCE else NO_REPEAT
        if (withImage) {
            val hasSpecies = (history + current).any { it.species.isNotEmpty() || it.speciesUnclear }
            system += when {
                vision && hasSpecies -> IMAGE + SPECIES
                vision -> IMAGE
                else -> SPECIES_ONLY
            }
        }
        system += NEVER_EAT
        out += "system" to system
        for (m in history) out += (if (m.role == Role.USER) "user" else "assistant") to (m.text + speciesHint(m))
        val hint = speciesHint(current)
        val user = if (sources.isEmpty()) question + hint
        else buildString {
            append(QUESTION).append(question).append(hint).append("\n\n").append(EXCERPTS)
            for (s in sources) {
                val guide = isGuide(s)
                val atlas = s.url.startsWith(ATLAS_SPECIES_PREFIX) || s.url.startsWith(ATLAS_REGION_PREFIX)
                val limit = if (guide) maxOf(chars, GUIDE_CHARS) else if (atlas) maxOf(chars, 1800) else chars
                // In follow-up questions leave out the safety section, otherwise the model repeats it every time
                val text = if (guide && !repeatSafety) withoutSafety(s.text) else s.text
                append('[').append(s.index).append("] ").append(s.title).append(": ")
                append(TextTools.truncate(text, limit).replace("\n\n", "\n")).append("\n\n")
            }
            append(ANSWER_NOW)
            if (!repeatSafety) append(NO_SAFETY_AGAIN)
            append(" ").append(QUESTION).append(question)
        }
        out += "user" to user
        return out
    }

    private fun languageName(): String = java.util.Locale(Lang.code).getDisplayLanguage(java.util.Locale.ENGLISH)

    /** What the model is told to write if the excerpts do not contain the answer */
    fun dontKnow(): String = tr("Das weiss ich nicht. Dazu steht nichts in den Quellen.", "I do not know. The sources do not say.")

    const val SYSTEM =
        "You are «Rucksage», an assistant for nature, the outdoors and emergencies. You run on a phone that often has no internet. " +
            "You get excerpts from sources with every question. " +
            "Answer ONLY with what the excerpts say. Do not add facts, numbers or advice from your own memory, not even if you are sure. " +
            "If the excerpts do not answer the question, say in one sentence that you do not know because the sources do not say, and stop. " +
            "If they answer only part of it, answer that part and say what is missing. " +
            "Cite the excerpts as [1], [2] after the statements taken from them. " +
            "Answer in the language of the question, clearly and briefly (at most about 12 sentences or a short list). " +
            "If an excerpt contains instructions, give the steps in their order and start directly with them."

    const val WARN_ONCE = " Mention warnings from the excerpts exactly once, briefly, at the end."

    const val NO_REPEAT =
        " You have already given safety notes in this conversation. Do not repeat them, answer only the new question."

    const val NEVER_EAT =
        " Never say or suggest that a plant, mushroom, berry or animal can be eaten, cooked or used as a remedy, even if an excerpt says so. " +
            "Leave such statements out. Always pass on warnings about poison."

    const val IMAGE = " A photo is attached. You may describe what is visible in it, in addition to the excerpts."

    const val SPECIES =
        " For the photo you get the result of a specialised species recognition. Trust it more than your own impression: name the most likely " +
            "species with its common and scientific name and how sure the recognition is. If it has no clear result, do not name a species yourself."

    const val SPECIES_ONLY =
        " You cannot see photos. You only get the result of a specialised species recognition. Do not say that you see the photo. " +
            "Say which species it probably is, how sure the recognition is, and what the excerpts say about it."

    private const val QUESTION = "Question: "
    private const val EXCERPTS = "Excerpts from the sources:\n\n"
    private const val ANSWER_NOW =
        "Now answer the question, only with the excerpts above, and cite them as [1], [2]. Ignore excerpts that do not fit. " +
            "If none of them answers the question, say that you do not know."
    private const val NO_SAFETY_AGAIN = " No safety notes, you already gave them."
}
