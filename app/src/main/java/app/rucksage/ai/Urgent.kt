package app.rucksage.ai

/**
 * Recognises questions about an emergency that is happening. For these the app shows the handbook chapter as it is
 * and does not ask a language model at all. Works for all languages of the app, whatever language is selected.
 * Pure Kotlin.
 */
object Urgent {
    // Order of the chapters in assets/notfall/, the same in every handbook
    const val FIRE = 0
    const val WET_FIRE = 1
    const val WATER = 2
    const val SIGNALS = 3
    const val COLD = 4
    const val FIRST_AID = 7
    const val TICK = 8
    const val LIGHTNING = 9
    const val SNAKE = 10
    const val POISONING = 11

    /** Something was eaten or swallowed (it has happened, not «may I eat it»). Latin words also match as the start of a word. */
    private val eaten = words(
        "ate|eaten|swallowed|sucked on|drank|in her mouth|in his mouth|in my mouth|chewed|licked|nibbled|tasted|has chewed|put in his mouth|put in her mouth|put it in his mouth|put it in her mouth|" +
            "gegessen|geleckt|gelutscht|getrunken|in den mund|zerkaut|abgeleckt|probiert|genascht|runtergeschluckt|verschluckt|geschluckt|gekaut|in den mund genommen|" +
            "yedi|yediğim|emmiş|emdi|yaladı|içti|ağzına|yemişler|yediler|yemişti|çiğnemiş|tattı|yedim|yedik|yemiş|yemis|yuttu|yuttum|yutmuş|ağzına aldı|çiğnedi|" +
            "comió|bebió|en la boca|masticó|probó|se tragó|comio|comido|comimos|he comido|tragó|tragado|" +
            "mangé|bu de|dans la bouche|mâché|goûté|avalé|" +
            "comeu|bebeu|na boca|mastigou|provou|comi|comemos|engoliu|engoli|" +
            "съел|съела|жевал|попробовал|наелс|поел|проглотил|наел|" +
            "吃了|吞下|嚼了|误食|吞了|吃下|吃过|" +
            "खाया|खा गया|खा गई|चबा|खा लिया|खा ली|खा लिए|खाई|निगल|" +
            "খেয়েছে|চিবিয়ে|খেয়ে নি|খেয়েছি|খেয়ে ফেল|গিলে|" +
            "أكلت|مضغ|تذوق|أكل طفل|أكل ابن|لقد أكل|تناول|ابتلع|بلع",
    )

    /** Things from nature that can be poisonous */
    internal val wild = words(
        "mushroom|toadstool|fungus|fungi|berry|berries|plant|leaf|leaves|seed|root|flower|herb$|herbs$|bulb|acorn|" +
            "pilz|beere|pflanze|blatt|blätter|samen|wurzel|blume|blüte|kraut|kräuter|knolle|eichel|" +
            "mantar|meyve|böğürtlen|bitki|yaprak|tohum|kök|çiçek|yabani ot|şifalı ot|yaban |" +
            "seta|hongo|baya|planta|hoja|semilla|raíz|raiz|flor|hierba|" +
            "champignon|baie|plante|feuille|graine|racine|fleur|herbe|" +
            "cogumelo|baga|folha|semente|erva|" +
            "гриб|ягод|растени|лист|семен|корень|корн|цвет|трав|" +
            "蘑菇|菌|浆果|野果|植物|叶子|种子|野草|" +
            "मशरूम|कुकुरमुत्त|बेरी|पौध|पत्त|बीज|जंगली|" +
            "মাশরুম|বেরি|গাছ|উদ্ভিদ|পাতা|বীজ|বুনো|" +
            "فطر|توت|نبات|ورق|بذور|عشب",
    )

    /** «My daughter ate lily of the valley»: the plant may have a name the app does not know */
    private val personal = words(
        "my$|i$|we$|our$|he$|she$|they$|someone|somebody|child|kid|toddler|baby|boy$|girl|" +
            "mein|unser|ich$|wir$|er$|sie$|jemand|kind$|kinder|" +
            "çocuğ|çocuk|oğlu|kızı|eşim|babam|annem|kardeş|arkadaş|bebe|biri$|torun|köpeğim|yedim|yedik|yuttum|" +
            "mi$|mis$|nuestr|alguien|niñ|hij|mon$|ma$|mes$|notre|quelqu|enfant|bébé|meu|minha|alguém|criança|filh|мой|моя|мои|я$|мы$|ребён|ребен|сын|дочь|кто-то|" +
            "我|孩子|他|她|有人|儿子|女儿|मैंने|मेर|बच्च|किसी ने|আমি|আমার|বাচ্চা|ছেলে|মেয়ে|কেউ|ابن|طفل|زوج|أنا|صديق",
    )

    private val fall = words("fell down|fell off|fell from|gestürzt|abgestürzt|düştü$|uçurumdan|se ha caído|se cayó|est tombé|caiu|упал|упала|摔|गिर गए|गिर गया|गिर गई|পড়ে গেছে|سقط")

    private val poisoned = words(
        "poisoned|poisoning|vergiftet|vergiftung|zehirlendi|zehirlenme|zehirlenmiş|envenenad|intoxicad|intoxicación|envenenamiento|empoisonné|" +
            "intoxiqué|intoxication|empoisonnement|envenenou|intoxicação|envenenamento|отравил|отравлен|中毒|ज़हर खा|जहर खा|विषाक्त|বিষক্রিয়া|বিষ খে|تسمم",
    )

    private val badSigns = words(
        "vomit|throwing up|stomach hurts|belly hurts|feel sick|threw up|throws up|diarrh|nause|dizzy|feels sick|stomach ache|stomach pain|cramps|hallucinat|" +
            "erbricht|ist schlecht|ist mir schlecht|uns allen schlecht|erbrechen|durchfall|krämpfe|schwindl|erbrechen|übergibt|übergeben|bauchschmerz|bauchweh|übel|" +
            "kusuyor|midem|midesi|karnım|karnı|ishal|baş dönmesi|başı dönüyor|mide bulantısı|kustu|kusma|karnı ağrıyor|karnım ağrıyor|midesi bulan|midem bulan|" +
            "vomitando|vomitó|dolor de estómago|vomit|vomi|mal au ventre|dor de barriga|рвота|рвёт|рвет|тошнит|болит живот|呕吐|肚子疼|उल्टी|पेट दर्द|বমি|পেট ব্যথা|يتقيأ|قيء|ألم في البطن",
    )

    private val snake = words("snake|viper|adder|cobra|rattler|schlange|kreuzotter|viper|yılan|engerek|serpiente|víbora|culebra|serpent|vipère|cobra|serpente|víbora|змея|змеи|гадюк|蛇|साँप|सांप|সাপ|أفعى|ثعبان|افعى|حية")
    private val bite = words(
        "bit me|bit my|bit him|bit her|bitten|bite|has bit|gebissen|biss$|ısırdı|soktu|ısırması|ısırığı|ısırmış|mordió|mordedura|mordido|picado|picó|mordu|morsure|piqué|picou|mordeu|picada|mordida|" +
            "укусил|укус|咬|काट|ডংশ|দংশ|কামড়|لدغ|عض",
    )
    private val tick = words("tick$|ticks$|zecke|kene|garrapata|tique|carrapato|клещ|蜱|किलनी|টিক পোকা|এঁটেল|قراد")
    private val tickEvent = words(
        "bit me|bitten|bite|stuck|in my|on my|remove|attached|pull|gebissen|gestochen|entferne|in meinem|an meinem|in der|stich|steckt|ısırdı|yapıştı|kene var|altımda|bacağımda|kolumda|çıkar|tutundu|ısırığı|quitar|picado|dans le|dans la|sur mon|pegada|enlever|retirer|piqué|remover|tirar|grudado|удалить|вытащить|впил|укус|присос|" +
            "咬|拔|काट|हटा|निकाल|কামড়|সরা|لدغ|إزالة|ازالة",
    )

    private val firstAid = words(
        "unconscious|no pulse|find a pulse|cut his|cut her|cut my|won't stop$|looks bent|not moving|doesn't move|unresponsive|not responding|doesn't respond|does not respond|won't wake up|passed out|fainted|blacked out|bleeding|blood is pouring|blood keeps|losing blood|lots of blood|drowned|drowning|cardiac|stroke|deep cut|cut himself|cut herself|cut myself|electrocuted|concussion|hit his head|hit her head|hit my head|fell off|fell from|broken bone|not breathing|isn't breathing|stopped breathing|can't breathe|cannot breathe|cardiac arrest|heart attack|no pulse|collapsed|bleeding heavily|bleeding a lot|heavy bleeding|severe bleeding|won't stop bleeding|bleeding won't stop|" +
            "bleeding badly|broke my leg|broken leg|broke his leg|broke her leg|broken arm|open fracture|choking|severe burn|struck by lightning|hit by lightning|seizure|anaphyla|" +
            "bewusstlos|geschnitten|puls$|steht schief|bewegt sich nicht|umgekippt|zusammengebrochen|kollabiert|reagiert nicht|nicht ansprechbar|ohne bewusstsein|wacht nicht auf|blutet|blutung|verblutet|viel blut|tiefe wunde|tiefer schnitt|ertrunken|ertrink|stromschlag|gehirnerschütterung|abgestürzt|knochenbruch|gebrochen$|bekommt keine luft|schlaganfall|ohnmächtig|atmet nicht|keine atmung|kein puls|herzstillstand|herzinfarkt|blutet stark|starke blutung|hört nicht auf zu bluten|blutung stoppen|bein gebrochen|arm gebrochen|offener bruch|erstickt|verschluckt sich|vom blitz getroffen|krampfanfall|" +
            "bilinci kapalı|nabzı|nabız|kestim|kesti$|eğri duruyor|kıpırda|hareket etmiyor|düşüp kaldı|yere yığıldı|yığıldı|bayılmış|tepki vermiyor|cevap vermiyor|uyanmıyor|kendinden geçti|kan geliyor|kan akıyor|kanıyor|kanama|kan kaybı|derin kesik|derin yara|boğuldu|elektrik çarptı|kafasını çarptı|kemiği kırıldı|kırıldı$|nefessiz|felç geçir|bilinçsiz|bilincini kaybetti|bayıldı|nefes almıyor|nefes alamıyor|nabzı yok|kalbi durdu|kalp krizi|çok kanıyor|çok kan kaybediyor|kanama durmuyor|kanamayı|kanaması|şiddetli kanama|bacağı kırıldı|bacağım kırıldı|kolu kırıldı|kolum kırıldı|açık kırık|boğuluyor|yıldırım çarptı|nöbet geçiriyor|" +
            "inconsciente|no se mueve|salir sangre|desmay|no responde|no reacciona|sangra|sangrado|sangrando|mucha sangre|corte profundo|ahogad|hueso roto|se ha roto|no puede respirar|no respira|sin pulso|paro cardíaco|infarto|sangra mucho|hemorragia|no para de sangrar|pierna rota|brazo roto|se ahoga|se está ahogando|alcanzado por un rayo|" +
            "inconscient|ne bouge plus|pouls|évanoui|ne réagit|ne répond|saigne|saignement|beaucoup de sang|coupure profonde|noyé|noyade|os cassé|s'est cassé|n'arrive plus à respirer|ne respire plus|ne respire pas|arrêt cardiaque|crise cardiaque|saigne beaucoup|hémorragie|jambe cassée|bras cassé|s'étouffe|frappé par la foudre|" +
            "não respira|não se mexe|desmai|não responde|não reage|sangr|muito sangue|corte profundo|afogad|osso quebrado|quebrou|sem pulso|parada cardíaca|sangrando muito|sangra muito|não para de sangrar|perna quebrada|braço quebrado|engasgad|atingido por um raio|desmaiou|" +
            "без сознания|не двигается|не шевел|пульс|упал в обморок|упала в обморок|обморок|не реагирует|не отвечает|не приходит в себя|кровь|кровотечен|кровоточит|тонет|утонул|перелом|сломал|потерял сознание|потеряла сознание|не дышит|нет пульса|остановка сердца|сильное кровотечение|сильно кровоточит|сильно идёт кровь|сломал ногу|сломал руку|подавился|задыхается|ударила молния|" +
            "昏迷|倒下|不动了|脉搏|晕倒|昏倒|没有反应|没反应|叫不醒|流血|出血|溺水|触电|失去意识|没有呼吸|不呼吸|停止呼吸|没有脉搏|心脏骤停|大出血|血流不止|止血|骨折|窒息|噎住|被雷击|" +
            "बेहोश|हिल नहीं|होश नहीं|जवाब नहीं दे|गिर पड़|खून आ|खून निकल|डूब|करंट लग|साँस नहीं|सांस नहीं|नाड़ी नहीं|दिल का दौरा|बहुत खून|खून नहीं रुक|खून बह|हड्डी टूट|पैर टूट|दम घुट|बिजली गिर|" +
            "অজ্ঞান|নড়ছে না|জ্ঞান হার|সাড়া দিচ্ছে না|রক্ত ঝর|রক্ত বের|ডুবে|বিদ্যুৎস্পৃষ্ট|শ্বাস নিচ্ছে না|নিঃশ্বাস নিচ্ছে না|হার্ট অ্যাটাক|রক্তপাত|রক্ত পড়|রক্ত বন্ধ|হাড় ভেঙে|পা ভেঙে|দম বন্ধ|বজ্রপাতে আহত|" +
            "فاقد الوعي|لا يتحرك|لا تتحرك|أغمي|مغمى|لا يستجيب|لا تستجيب|دم كثير|تنزف|غرق|صعقة كهرب|فاقدة الوعي|فقد الوعي|لا يتنفس|لا تتنفس|لا نبض|سكتة قلبية|نوبة قلبية|نزيف|ينزف|كسر في|كسرت|يختنق|صعقه البرق|ضربته الصاعقة",
    )

    private val cold = words(
        "hypothermia|hypothermic|can't feel my fingers|can't feel my toes|white and hard|stopped shivering|freezing here|frostbite|frostbitten|shivering|freezing to death|fell into the ice|fell through the ice|unterkühl|erfrier|spüre meine zehen nicht|spüre meine finger nicht|zittert stark|ins eis eingebrochen|hipotermi|donuyor|parmaklarımı hissetmiyorum|hissetmiyorum|donmak üzere|titriyor|soğuktan titr|buza düştü|" +
            "hipotermia|congelación|tiritando|hypothermie|gelure|grelotte|congelamento|tremendo de frio|переохлажд|обморож|замерза|дрожит от холода|失温|冻伤|发抖|हाइपोथर्मिया|ठंड से काँप|ठंड से कांप|शीतदंश|হাইপোথার্মিয়া|ঠান্ডায় কাঁপ|انخفاض حرارة الجسم|قضمة الصقيع|يرتجف من البرد",
    )

    /**
     * Number of the handbook chapter to show, or null if the question is not about an emergency.
     * [withPhoto]: a photo is attached («my child ate this»). [dangerousSpecies]: the question names a dangerous species or a fungus.
     */
    fun chapter(question: String, withPhoto: Boolean = false, dangerousSpecies: Boolean = false): Int? {
        val q = EmergencyGuide.fold(question)
        val natural = wild.hit(q) || withPhoto || dangerousSpecies
        return when {
            firstAid.hit(q) -> FIRST_AID
            fall.hit(q) && personal.hit(q) -> FIRST_AID
            snake.hit(q) && bite.hit(q) -> SNAKE
            eaten.hit(q) && (natural || personal.hit(q)) -> POISONING
            poisoned.hit(q) && !isGeneral(q) -> POISONING
            badSigns.hit(q) && natural -> POISONING
            tick.hit(q) && tickEvent.hit(q) -> TICK
            cold.hit(q) -> COLD
            else -> null
        }
    }

    /** Questions about poisoning as a topic («history of food poisoning») still get the chapter only if it fits a person. */
    private fun isGeneral(q: String) = Regex("\\b(history|geschichte|tarih\\w*|historia|histoire|história)\\b").containsMatchIn(q)

    internal class Words(val starts: List<Regex>, val anywhere: List<String>) {
        fun hit(q: String) = anywhere.any { it in q } || starts.any { it.containsMatchIn(q) }
    }

    /**
     * Words separated by |. Latin and Cyrillic ones must begin where a word begins (so «rate» is not «ate»); scripts
     * without spaces or with prefixes are searched anywhere. Words of up to three letters and words ending in $ must match whole.
     */
    internal fun words(list: String): Words {
        val all = list.split('|').map { EmergencyGuide.fold(it) }.filter { it.isNotBlank() }
        val (alphabetic, other) = all.partition { w -> w.first() < '\u0530' }
        return Words(
            alphabetic.chunked(40).map { part ->
                Regex(part.joinToString("|", "(?<![\\p{L}])(?:", ")") { Regex.escape(it.removeSuffix("$")) + if (it.length <= 3 || it.endsWith("$")) "(?![\\p{L}])" else "" })
            },
            other,
        )
    }
}
