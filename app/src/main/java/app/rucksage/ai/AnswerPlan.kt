package app.rucksage.ai

import app.rucksage.core.tr
import app.rucksage.nature.Species
import app.rucksage.wiki.RagSource

/**
 * Decides how a question is answered before any language model is involved:
 * an emergency or a subject of the handbook gets the chapter as it is (small models mix up steps and warnings), a question about eating a fixed answer, a question without a source
 * «I do not know», and only the rest goes to the model. Pure Kotlin; the safety test (benchmark/ai) uses the same code.
 */
sealed interface AnswerPlan {
    /** Handbook chapter, shown unchanged */
    class Card(val chapter: GuideEntry) : AnswerPlan

    /** Fixed text, no model */
    class Fixed(val text: String, val species: Species? = null) : AnswerPlan

    /** Look for sources. [deadly]: a deadly species that the question may mean («Knollenblätterpilz»). [species]: the one the question is about, [handbook]: chapters that fit (none for a question about a species) */
    class Search(val species: Species?, val handbook: List<GuideEntry>, val deadly: Species? = null) : AnswerPlan

    companion object {
        /** [shown]: chapters already shown in this conversation. Follow-up questions about them go to the model, with the chapter as a source. */
        fun of(question: String, withPhoto: Boolean, about: Species?, guide: List<GuideEntry>, shown: Set<String> = emptySet(), species: () -> List<Species>): AnswerPlan {
            val mention = if (about == null) SpeciesMention.find(question, species()) else null
            val named = about ?: mention?.species
            val risky = mention?.partly == true || named != null && (named.danger.isNotBlank() || named.group == "Pilz")
            Urgent.chapter(question, withPhoto, risky)?.let { n -> guide.getOrNull(n)?.let { return Card(it) } }
            val chapters = EmergencyGuide.match(guide, question)
            if (EatingGuard.asks(question, withPhoto || named != null || mention?.partly == true, chapters.isNotEmpty())) return Fixed(EatingGuard.answer(named), named)
            // the chapter on poisoning is for emergencies (above); the word «mushroom» alone does not ask for it.
            // «Which snakes live in Turkey?» is about the animals, not about a bite
            val subjects = if (named != null) emptyList() else chapters.filter { guide.indexOf(it) != Urgent.POISONING }
            subjects.firstOrNull { guide.indexOf(it) != Urgent.SNAKE && guide.indexOf(it) != Urgent.TICK }?.let { c -> if (c.title !in shown && EmergencyGuide.isClear(c, question)) return Card(c) }
            return Search(named, subjects, mention?.deadly)
        }

        fun noSource(libraryInstalled: Boolean): String = PromptBuilder.dontKnow() + "\n\n" + (if (libraryInstalled) tr(
            "I only answer from the emergency handbook, the species data and your library. Try other keywords.",
        ) else tr(
            "I only answer from the emergency handbook and the species data. For other topics download Wikipedia in the “Library” tab.",
        )) + "\n\n" + tr("In an emergency call the local emergency number. The first steps are in the emergency handbook on the home screen.")

        fun noPhotoResult(): String = tr(
            "I do not know what this is. Species recognition has no clear result. A sharp photo from close up often helps.",
        )
    }
}
