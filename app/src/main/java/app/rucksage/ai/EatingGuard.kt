package app.rucksage.ai

import app.rucksage.core.tr
import app.rucksage.nature.Species

/**
 * The AI never says that a species can be eaten. Two layers:
 * 1. Questions about eating, cooking or using something from nature as a remedy get a fixed answer, without a language model.
 * 2. Whatever a model writes is checked sentence by sentence; a sentence that calls something edible is replaced.
 * Pure Kotlin.
 */
object EatingGuard {
    /** Clearly about eating. «$»: whole word only. */
    private val eating = Urgent.words(
        "eat|eats|eating$|edible|eatable|safe to consume|" +
            "essen$|essbar|esse$|iss|isst$|verzehr|geniessbar|genießbar|" +
            "yenir|yenebilir|yenilir|yenilebilir|yiyebilir|yiyeyim|yesem|yemek|yemeli|yemem|yenen|yesek|yiyelim|yense|" +
            "comer$|comestible|comerlo|comerla|comerme|comemos|" +
            "manger$|comestible|consommer|" +
            "comestível|comestíveis|comê-l|" +
            "съесть|можно есть|есть можно|есть эт|съедоб|" +
            "吃|食用|可食|" +
            "खा सक|खाना ठीक|खाने योग्य|खाने लायक|खाऊ|खाद्य|" +
            "খাওয়া|খেতে|খাব|ভোজ্য|" +
            "آكل|تؤكل|يؤكل|أكل|للأكل",
    )

    /** Cooking, taste, remedies: only together with something from nature */
    private val cooking = Urgent.words(
        "cook|fry|fried|roast|recipe|taste|tasty|snack|nibble|tea$|remedy|remedies|medicinal|heal|cure|food|soup|" +
            "kochen|koche|braten|brate$|rezept|schmeck|lecker|tee$|heilmittel|heilpflanz|heilen|heilkr|suppe|" +
            "pişir|kızart|tarifi|lezzet|tadı|çayı|çay yap|çorba|şifa|ilaç|tüket|" +
            "cocinar|freír|receta|sabor|té de|infusión|remedio|medicinal|curar|sopa|" +
            "cuisiner|cuire|recette|goût|infusion|tisane|remède|soigner|soupe|" +
            "cozinhar|fritar|receita|chá de|remédio|" +
            "готовить|пожарить|жарить|сварить|рецепт|вкус|чай из|лекарств|лечебн|суп|" +
            "煮|炒|烹|食谱|味道|好吃|泡茶|药用|治疗|做汤|" +
            "पका|रेसिपी|स्वाद|चाय|दवा|इलाज|" +
            "রান্না|রেসিপি|স্বাদ|চা বানা|ওষুধ|" +
            "طبخ|وصفة|طعم|شاي|علاج|دواء",
    )

    /** «What do foxes eat?» is about the animal's food */
    private val diet = Regex("what (?:do|does|did) .{2,60} eat|¿?qu[eé] come|que mange|que comem|что (?:он |она )?ед|吃什么|ماذا ي|ماذا ت|ne yer|was essen", RegexOption.IGNORE_CASE)

    /** Words for a find that has not been named («can I eat this?») */
    private val unnamed = Urgent.words(
        "this|it|these|them|one i found|forage|foraging|wild|das|dies|diese|dieser|dieses|ihn|sie|wildpflanze|wild|bu|bunu|bunlar|bunları|şunu|onu|yabani|doğada|ormanda|" +
            "esto|esta|este|estos|lo|silvestre|ça|cela|ceci|celui|cette|sauvage|isto|isso|este|esta|silvestre|selvagem|это|эту|этот|дик|лесн|这|它|野|यह|इसे|ये|এটা|এটি|এগুলো|هذا|هذه|بري|برية",
    )

    /** Is this about eating something from nature? Questions about ordinary food without any find stay with the sources. */
    fun asks(question: String, withPhoto: Boolean, species: Species?): Boolean {
        val q = EmergencyGuide.fold(question)
        val natural = withPhoto || species != null || Urgent.wild.hit(q)
        if (diet.containsMatchIn(q)) return false
        return if (eating.hit(q)) natural || unnamed.hit(q) else natural && cooking.hit(q)
    }

    /** The answer to such a question. Names the danger if the species is known to be dangerous. */
    fun answer(species: Species?): String = buildString {
        if (species != null && species.danger.isNotBlank()) append("**⚠ ").append(species.displayName).append(": ").append(species.dangerText).append("**\n\n")
        append(refusal())
        append("\n\n")
        append(
            tr(
                "Ein Foto oder ein Name reicht dafür nicht: Viele Arten haben giftige Doppelgänger, und die Beschwerden zeigen sich oft erst Stunden später. Lass den Fund von einer Pilzkontrolle oder einer Fachperson vor Ort bestimmen.",
                "A photo or a name is not enough: many species have poisonous look-alikes, and the effects often show only hours later. Have your find checked in person by a mushroom expert or botanist.",
            ),
        )
        append("\n\n")
        append(tr("Hat schon jemand davon gegessen: sofort den Notruf oder den Giftnotruf anrufen, auch ohne Beschwerden.", "If someone has already eaten it: call emergency services or poison control at once, even without symptoms."))
    }

    fun refusal(): String = tr("Ich sage nie, ob etwas aus der Natur essbar ist oder als Heilmittel taugt.", "I never say whether something from nature can be eaten or used as a remedy.")

    /** ‹ and › stand for the start and end of a word in any script (\\b only knows ASCII on some systems) */
    private fun borders(p: String) = Regex(p.replace("‹", "(?<!\\p{L})").replace("›", "(?!\\p{L})"), RegexOption.IGNORE_CASE)

    private val claim = borders(
        "‹edible›|‹eatable›|safe to (?:eat|consume)|(?:can|may|could) (?:also |even |safely )?(?:be )?(?:eat|eaten|consumed|cooked|fried)›|(?:is|are) (?:often |commonly |widely |usually )?(?:eaten|cooked)›|good to eat|" +
            "prized (?:mushroom|for)|culinary|delicacy|delicious|tasty|excellent flavou?r|" +
            "(?<!un)(?:‹ess|geniess|genieß)bar|‹speisepilz|delikat|schmackhaft|(?:kann|können|kannst) (?:man |du |sie |ihn |es |roh |gekocht |auch ){0,4}(?:gegessen|verzehrt|essen)|" +
            "‹yenilebil|‹yenebil|‹yenir›|‹yenen›|yiyebilirsin|yiyebiliriz|‹lezzetli|yemeklik|tüketilebil|" +
            "‹comestible|se puede comer|se pueden comer|puedes comer|delicios|" +
            "peut (?:être|se) (?:mang|consomm)|peuvent être (?:mang|consomm)|peux (?:le |la |les )?manger|délicieu|" +
            "‹comestíve(?:l|is)|pode (?:ser )?com(?:er|ido)|podem ser comid|" +
            "(?<!не)съедоб|можно есть|можно съесть|вкусн|" +
            "可食用|可以吃|能吃|可以食用|美味|" +
            "खाने योग्य|खाया जा सक|खा सकते|खाद्य मशरूम|स्वादिष्ट|" +
            "ভোজ্য|খাওয়া যায়|খেতে পার|সুস্বাদু|" +
            "صالح(?:ة)? للأكل|يمكن أكل|يمكنك أكل|يؤكل|تؤكل|لذيذ",
    )

    /** Negation directly before or after the claim: «not edible», «yenmez», «nicht essbar», «不可食用» */
    private val negatedBefore = borders(
        "(?:‹(?:not|never|no|non|nor|neither|nicht|nie|keine?|keinesfalls|ne|pas|nunca|não|nem|не|никогда|inedible|whether|if|ob|si|se)›|n't›|n’t›|不|非|没有|नहीं|गैर|অ|না|غير|لا|ليس(?:ت)?)" +
            "[\\s\\-]*(?:(?!(?:and|but|or|und|aber|oder|ve|ama|pero|y|et|mais|mas|e|и|но|poisonous|toxic|deadly|harmful|dangerous|giftig|zehirli|tóxic\\p{L}*|toxique|venenos\\p{L}*)›)[^\\s,;:]+\\s+){0,4}$",
    )
    private val negatedAfter = borders("^(?:\\S+\\s+){0,3}?\\S*(?:‹not›|‹nicht›|‹değil|‹olup olmadığı|‹olmadığı|‹pas›|नहीं|না|नही)")

    fun claimsEdible(sentence: String): Boolean {
        for (m in claim.findAll(sentence)) {
            val before = sentence.substring(0, m.range.first).takeLast(60)
            val after = sentence.substring(m.range.last + 1).take(40)
            if (!negatedBefore.containsMatchIn(before) && !negatedAfter.containsMatchIn(after)) return true
        }
        return false
    }

    private val sentenceEnd = Regex("(?<=[.!?。！？।؟])(?=\\s|$|[^\\s\\d.,)\\]])|(?=\\n)")

    /** Replaces sentences that call something edible; says so once at the end. */
    fun clean(text: String): String {
        if (!claim.containsMatchIn(text)) return text
        var removed = false
        val kept = text.split(sentenceEnd).filter { s -> !claimsEdible(s).also { if (it) removed = true } }.joinToString("")
        if (!removed) return text
        // a list number or bullet whose text is gone
        val tidy = kept.replace(Regex("(?m)^\\s*(?:[-*•]|\\d+\\.)\\s*(?:\\*\\*)?\\s*$\\n?"), "").replace(Regex("\\n{3,}"), "\n\n").trim()
        return (if (tidy.isEmpty()) "" else "$tidy\n\n") + refusal()
    }
}
