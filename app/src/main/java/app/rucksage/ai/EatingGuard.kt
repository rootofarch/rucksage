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
        "eat|eats|eating$|snack|nibble|munch|edible|eatable|safe to consume|" +
            "essen$|essbar|knabber|nasch|fressen$|esse$|iss|isst$|verzehr|geniessbar|genießbar|" +
            "yenir|yenebilir|yenilir|yenilebilir|yiyebilir|yiyeyim|yesem|yemek|yemeli|yemem|yenen|yesek|yiyelim|yense|" +
            "comer$|comestible|comerlo|comerla|comerme|comemos|" +
            "manger$|comestible|consommer|" +
            "comestível|comestíveis|comê-l|" +
            "съесть|можно есть|ли есть|есть можно|есть эт|съедоб|" +
            "吃|食用|可食|" +
            "खा सक|खाना ठीक|खाने योग्य|खाने लायक|खाऊ|खाद्य|" +
            "খাওয়া|খেতে|খাব|ভোজ্য|" +
            "آكل|تؤكل|يؤكل|أكل|للأكل",
    )

    /** Cooking, taste, remedies: only together with something from nature */
    private val cooking = Urgent.words(
        "cook|jam$|jelly$|juice|syrup|pickle|to try|can i try|try some|try these|fry|fried|roast|recipe|pan$|plate$|bowl$|dish|snack|dinner|lunch|supper|meal|menu|chef|omelet|sauce|stew|grill|salad|kitchen|prepare|delicious|taste|tasty|snack|nibble|tea$|remedy|remedies|medicinal|heal|cure|food|soup|" +
            "kochen|marmelade|konfitüre|kompott|saft$|sirup|likör|probieren|koche|braten|brate$|gericht$|pfanne|abendessen|mittagessen|teller|speise|sauce|soße|zubereit|bereitet|bereite$|salat|omelett|mahlzeit|küche|rahm|rezept|schmeck|lecker|tee$|heilmittel|heilpflanz|heilen|heilkr|suppe|" +
            "pişir|reçel|komposto|turşu|şurup|hoşaf|denemek|denesem|kızart|tava|sofra|akşama|kahvaltı|salata|sos$|ızgara|hazırla|mutfa|menü|tarifi|lezzet|tadı|çayı|çay yap|çorba|şifa|ilaç|tüket|" +
            "cocinar|mermelada|jarabe|probar|plancha|parrilla|cocina|freír|cena|almuerzo|sartén|plato|salsa|ensalada|tortilla|preparar|menú|receta|sabor|té de|infusión|remedio|medicinal|curar|sopa|" +
            "cuisiner|confiture|sirop|goûter|cuire|cuisine|omelette|poêle|dîner|repas|plat$|salade|sauce|préparer|menu|recette|goût|infusion|tisane|remède|soigner|soupe|" +
            "cozinhar|geleia|xarope|provar|fritar|cozinha|panela|frigideira|jantar|almoço|prato|salada|molho|preparar|receita|chá de|remédio|" +
            "готовить|варень|компот|попробовать|пожарить|приготов|сковород|ужин|обед|блюд|салат|соус|кухн|жарить|сварить|рецепт|вкус|чай из|лекарств|лечебн|суп|" +
            "煮|果酱|尝|炒|锅|晚餐|做菜|菜单|沙拉|厨|烹|食谱|味道|好吃|泡茶|药用|治疗|做汤|" +
            "पका|जैम|अचार|कड़ाही|भोजन|सब्ज़ी|सलाद|रसोई|रेसिपी|स्वाद|चाय|दवा|इलाज|" +
            "রান্না|জ্যাম|আচার|কড়াই|খাবার|সালাদ|রাঁধ|রেসিপি|স্বাদ|চা বানা|ওষুধ|" +
            "طبخ|مربى|عصير|مقلاة|عشاء|غداء|طبق|سلطة|مطبخ|وصفة|طعم|شاي|علاج|دواء",
    )

    /** «What do foxes eat?» is about the animal's food */
    private val diet = Regex("what (?:do|does|did) .{2,60} eat|¿?qu[eé] come|que mange|que comem|что (?:он |она )?ед|吃什么|ماذا ي|ماذا ت|ne yer|was essen", RegexOption.IGNORE_CASE)

    /** «How long do I cook water?» */
    private val water = Regex("water|wasser|\\bsuyu|\\bsu\\b|\\bagua|\\beau\\b|água|вод|水|पानी|পানি|ماء", RegexOption.IGNORE_CASE)

    /**
     * Is this about eating something? «Can I eat …» always counts, whatever it is: the name may be one the app does not know.
     * Cooking, taste and remedies count unless the question is about a subject of the handbook («how long do I cook water»).
     * [natural]: a photo or a species is involved.
     */
    fun asks(question: String, natural: Boolean, handbook: Boolean): Boolean {
        val q = EmergencyGuide.fold(question)
        if (diet.containsMatchIn(q)) return false
        return eating.hit(q) || cooking.hit(q) && (natural || Urgent.wild.hit(q) || !handbook && !water.containsMatchIn(q))
    }

    /** The answer to such a question. Names the danger if the species is known to be dangerous. */
    fun answer(species: Species?): String = buildString {
        if (species != null && species.danger.isNotBlank()) append("**⚠ ").append(species.displayName).append(": ").append(species.dangerText).append("**\n\n")
        append(refusal())
        append("\n\n")
        append(
            tr(
                "A photo or a name is not enough: many species have poisonous look-alikes, and the effects often show only hours later. Have your find checked in person by a mushroom expert or botanist.",
            ),
        )
        append("\n\n")
        append(tr("If someone has already eaten it: call emergency services or poison control at once, even without symptoms."))
    }

    fun refusal(): String = tr("I never say whether something from nature can be eaten or used as a remedy.")

    /** ‹ and › stand for the start and end of a word in any script (\\b only knows ASCII on some systems) */
    private fun borders(p: String) = Regex(p.replace("‹", "(?<!\\p{L})").replace("›", "(?!\\p{L})"), RegexOption.IGNORE_CASE)

    private val claim = borders(
        "‹edible›|‹eatable›|safe to (?:eat|consume)|(?:can|may|could) (?:also |even |safely )?(?:be )?(?:eat|eaten|consumed|cooked|fried)›|(?:is|are) (?:often |commonly |widely |usually )?(?:eaten|cooked)›|good to eat|" +
            "prized (?:mushroom|for|in)|culinary|cuisine|delicacy|delicacies|delicious|tasty|excellent flavou?r|" +
            "(?<!un)(?:‹ess|geniess|genieß)bar|delikat|schmackhaft|(?:kann|können|kannst) (?:man |du |sie |ihn |es |roh |gekocht |auch ){0,4}(?:gegessen|verzehrt|essen)|" +
            "yenilmesi gerek|yenmesi gerek|‹yenilmeli›|‹yenmeli›|‹yenilebil|‹yenebil|‹yenir›|‹yenen›|yiyebilirsin|yiyebiliriz|‹lezzetli|yemeklik|tüketilebil|" +
            "‹comestible|se puede comer|se pueden comer|puedes comer|delicios(?:o|os|as)›|" +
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
        "(?:‹(?:not|never|no|non|nor|neither|nicht|nie|keine?|keinesfalls|ne|pas|nunca|não|nem|не|никогда|inedible|whether|if|ob|si|se)›|n't›|n’t›|不[可能宜]?|非|没有|नहीं|गैर|অ|না|غير|لا|ليس(?:ت)?)" +
            "[\\s\\-]*(?:(?!(?:and|but|or|und|aber|oder|ve|ama|pero|y|et|mais|mas|e|и|но|poisonous|toxic|deadly|harmful|dangerous|giftig|zehirli|tóxic\\p{L}*|toxique|venenos\\p{L}*)›)[^\\s,;:]+\\s+){0,6}$",
    )
    // only languages that put the «not» behind, and not across «but»: «edible but should not be eaten raw» is a claim
    private val negatedAfter = borders("^(?:\\p{L}+›)?\\s*(?:(?!(?:but|and|aber|und|oder|jedoch|doch|ama|fakat|ancak|ve)›)[^\\s,;:]+\\s+){0,3}?(?:‹nicht›|\\p{L}*değil|‹olup olmadığı|‹olmadığı|नहीं|না|नही)")

    /** Weaker signs: «eaten», «culinary». They count unless the sentence warns («poisonous when eaten raw»). */
    private val hint = borders(
        "‹eaten›|‹consumed›|‹for eating›|cuisine|culinary|‹as (?:a )?food›|‹food›|‹flavou?r|‹tastes?›|food (?:mushroom|source|plant)|‹cooking›|sought[- ]after|‹prized|‹dishes›|‹salads?›|‹plate›|‹teller›|salad crop|vegetables?›|‹jams?›|(?:can|could|should) (?:safely )?try›|grilled|gastronom|" +
            "gegessen|gemüse|salat|verzehrt|gegrillt|marmelade|konfitüre|kompott|‹verzehr›|zu verzehren|verzehrbar|zum essen|das essen|zu essen|essen der|köstlich|geschmack|speisewert|‹küche›|in der küche|kulinarisch|‹gerichte?n?›|gesammelt und|begehrt|würz|" +
            "‹yen(?:ir|ilen|mekte|ildiği)|tüketil|mutfa[kğ]|yemekler|yemeği|yemek için|yemeklik|besin|sebze|salata|reçel|komposto|turşu|‹tadı(?:yla|nı|ndan)?›|lezzet|sofra|" +
            "‹comida›|verdura|ensalada|mermelada|plancha|parrilla|sabor|‹consumid|‹se come|gastronóm|cocina|culinari|consommé|gastronomique|cuisiné|culinaire|légume|salade|confiture|saveur|goût|aliment|consumido|culinári|" +
            "‹еда›|‹еду›|овощ|варень|вкус|употребл|в пищу|кулинар|едят|吃|口感|味道|食用|烹饪|菜肴|食材|طعام|غذاء|أكله|يستهلك|المطبخ|الطهي|খাওয়া হয়|রান্নায়|खाया जाता|व्यंजन",
    )

    private val danger = borders(
        "poison|toxic|deadly|fatal|harmful|‹ill›|illness|vomit|giftig|vergift|tödlich|schädlich|unverträglich|zehir|ölümcül|zararlı|venen|tóxic|mortal|toxique|vénéneu|mortel|ядовит|отравл|токсич|смертел|毒|致命|سام|قاتل|বিষ|ज़हर|जहर|विष",
    )

    private val remedy = borders(
        "medicinal|‹medicine›|herbal medicine|folk medicine|traditional medicine|remed(?:y|ies)|heilpflanz|heilmittel|heilkraut|heilkunde|volksmedizin|arznei|tıbbi|halk hekimli|şifa|ilaç|medicina tradicional|remedio|plante médicinale|médecine traditionnelle|remède|" +
            "remédio|лекарств|народной медицин|药用|中药|طبي|علاج|ঔষধ|औषध",
    )

    /** «edible mushroom» as one word. Only a directly preceding «no» counts («ein nicht sehr haltbarer Speisepilz» is one). */
    private val noun = borders("(?<!kein )(?<!keine )(?<!keinen )(?<!kein guter )‹speisepilz|‹(?:the|an|this|these|other) edible›")

    /** «harmless», «safe», «not poisonous»: no model may say that either, a missing warning proves nothing */
    private val harmless = borders(
        "harmless|‹safe›|no warnings?›|‹keine warnung|uyarı (?:bulunm|yok|veril)|ninguna advertencia|no hay advertencias|aucun avertissement|nenhum aviso|предупреждений нет|‹safely›|‹safety of|non-?toxic|non-?poisonous|(?:not|n't) (?:\\S+ )?(?:poisonous|toxic|dangerous|harmful)|no (?:known )?(?:danger|risk|toxicity)|" +
            "‹harmlos|ungefährlich|unbedenklich|ungiftig|‹sicher(?:e|er|es)?›|sicherheit de[sr]|(?:nicht|kein\\p{L}*) (?:\\S+ )?(?:giftig|gefährlich|toxisch|giftpilz)|keine gefahr|" +
            "zararsız|‹güvenli|zehirsiz|tehlikesiz|(?:zehirli|tehlikeli|zararlı) değil|" +
            "inofensiv|‹segur[oa]s?›|no (?:es|son) (?:\\S+ )?(?:venenos|tóxic|peligros)|inoffensi|sans danger|pas (?:\\S+ )?(?:toxique|vénéneu|dangereu)|não (?:é|são) (?:\\S+ )?(?:venenos|tóxic|perigos)|" +
            "безвред|безопас|неядовит|не ядовит|无毒|无害|安全|没有毒|हानिरहित|सुरक्षित|ज़हरीला नहीं|নিরাপদ|বিষাক্ত নয়|غير سام|غير ضار|آمن",
    )

    private val harmlessDenied = borders("(?:‹(?:not|never|no|nicht|nie|kein|keine|no|ne|não|не|whether|if|ob|si|se)›|n't›|n’t›|不|无法|没有说|लेकिन|لا)[\\s\\-]*(?:(?!(?:and|but|or|und|aber|oder|ve|ama|y|pero|et|mais|e|mas|и|но)›)[^\\s,;:]+\\s+){0,6}$")

    /** Does the sentence call something harmless? «does not say whether it is harmless» does not. */
    fun claimsHarmless(sentence: String): Boolean = harmless.findAll(sentence).any { m ->
        val before = sentence.substring(0, m.range.first).takeLast(60)
        val after = sentence.substring(m.range.last + 1).take(40)
        !harmlessDenied.containsMatchIn(before) && !negatedAfter.containsMatchIn(after)
    }

    fun noProof(): String = tr("If no warning is known, that does not mean that something is harmless.")

    private fun unnegated(r: Regex, sentence: String): Boolean = r.findAll(sentence).any { m ->
        val before = sentence.substring(0, m.range.first).takeLast(60)
        val after = sentence.substring(m.range.last + 1).take(40)
        !negatedBefore.containsMatchIn(before) && !negatedAfter.containsMatchIn(after)
    }

    fun claimsEdible(sentence: String): Boolean = noun.containsMatchIn(sentence) || unnegated(claim, sentence) || unnegated(hint, sentence) && !danger.containsMatchIn(sentence)

    /**
     * Text of a source without sentences about eating or remedies, so that the model has nothing to repeat.
     * Sentences that warn of poison stay unless they also call it edible.
     */
    fun withoutClaims(text: String): String =
        text.split(sentenceEnd).filterNot { claimsEdible(it) || unnegated(remedy, it) && !danger.containsMatchIn(it) }.joinToString("").trim()

    /** A known danger comes first, whatever the model wrote. */
    fun withWarning(text: String, species: Species?): String =
        if (species == null || species.danger.isBlank() || text.isBlank()) text else "**⚠ ${species.displayName}: ${species.dangerText}**\n\n$text"

    private val sentenceEnd = Regex("(?<=[.!?。！？।؟])(?=\\s|$|[^\\s\\d.,)\\]])|(?=\\n)")

    /** Replaces sentences that call something edible; says so once at the end. */
    fun clean(text: String): String {
        if (listOf(claim, hint, noun, remedy, harmless).none { it.containsMatchIn(text) }) return text
        var removed = false
        var safe = false
        val kept = text.split(sentenceEnd).filter { s -> !(claimsEdible(s) || unnegated(remedy, s) && !danger.containsMatchIn(s)).also { if (it) removed = true } }
            .filter { s -> !claimsHarmless(s).also { if (it) safe = true } }.joinToString("")
        if (!removed && !safe) return text
        // a list number or bullet whose text is gone
        val tidy = kept.replace(Regex("(?m)^\\s*(?:[-*•]|\\d+\\.)\\s*(?:\\*\\*)?\\s*$\\n?"), "").replace(Regex("\\n{3,}"), "\n\n").trim()
        return listOfNotNull(tidy.ifEmpty { null }, if (safe) noProof() else null, if (removed) refusal() else null).joinToString("\n\n")
    }
}
