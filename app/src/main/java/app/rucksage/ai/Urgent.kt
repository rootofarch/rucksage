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
        "ate|eaten|swallowed|has chewed|put in his mouth|put in her mouth|put it in his mouth|put it in her mouth|" +
            "gegessen|verschluckt|geschluckt|gekaut|in den mund genommen|" +
            "yedi|yedim|yedik|yemiş|yemis|yuttu|yuttum|yutmuş|ağzına aldı|çiğnedi|" +
            "comió|comio|comido|comimos|he comido|tragó|tragado|" +
            "mangé|avalé|" +
            "comeu|comi|comemos|engoliu|engoli|" +
            "съел|поел|проглотил|наел|" +
            "吃了|误食|吞了|吃下|吃过|" +
            "खाया|खा लिया|खा ली|खा लिए|खाई|निगल|" +
            "খেয়েছে|খেয়েছি|খেয়ে ফেল|গিলে|" +
            "أكلت|أكل طفل|أكل ابن|لقد أكل|تناول|ابتلع|بلع",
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

    private val poisoned = words(
        "poisoned|poisoning|vergiftet|vergiftung|zehirlendi|zehirlenme|zehirlenmiş|envenenad|intoxicad|intoxicación|envenenamiento|empoisonné|" +
            "intoxiqué|intoxication|empoisonnement|envenenou|intoxicação|envenenamento|отравил|отравлен|中毒|ज़हर खा|जहर खा|विषाक्त|বিষক্রিয়া|বিষ খে|تسمم",
    )

    private val badSigns = words(
        "vomit|throwing up|feels sick|stomach ache|stomach pain|cramps|hallucinat|" +
            "erbricht|erbrechen|übergibt|übergeben|bauchschmerz|bauchweh|übel|" +
            "kusuyor|kustu|kusma|karnı ağrıyor|karnım ağrıyor|midesi bulan|midem bulan|" +
            "vomitando|vomitó|dolor de estómago|vomit|vomi|mal au ventre|dor de barriga|рвота|рвёт|рвет|тошнит|болит живот|呕吐|肚子疼|उल्टी|पेट दर्द|বমি|পেট ব্যথা|يتقيأ|قيء|ألم في البطن",
    )

    private val snake = words("snake|viper|adder|cobra|rattler|schlange|kreuzotter|viper|yılan|engerek|serpiente|víbora|culebra|serpent|vipère|cobra|serpente|víbora|змея|змеи|гадюк|蛇|साँप|सांप|সাপ|أفعى|ثعبان|افعى|حية")
    private val bite = words(
        "bit me|bit my|bit him|bit her|bitten|bite|has bit|gebissen|biss$|ısırdı|soktu|ısırması|ısırığı|ısırmış|mordió|mordedura|mordido|picado|picó|mordu|morsure|piqué|picou|mordeu|picada|mordida|" +
            "укусил|укус|咬|काट|ডংশ|দংশ|কামড়|لدغ|عض",
    )
    private val tick = words("tick$|ticks$|zecke|kene|garrapata|tique|carrapato|клещ|蜱|किलनी|টিক পোকা|এঁটেল|قراد")
    private val tickEvent = words(
        "bit me|bitten|bite|stuck|remove|attached|pull|gebissen|gestochen|entferne|stich|steckt|ısırdı|yapıştı|çıkar|tutundu|ısırığı|quitar|picado|pegada|enlever|retirer|piqué|remover|tirar|grudado|удалить|вытащить|укус|присос|" +
            "咬|拔|काट|हटा|निकाल|কামড়|সরা|لدغ|إزالة|ازالة",
    )

    private val firstAid = words(
        "unconscious|not breathing|isn't breathing|stopped breathing|can't breathe|cannot breathe|cardiac arrest|heart attack|no pulse|collapsed|bleeding heavily|bleeding a lot|heavy bleeding|severe bleeding|won't stop bleeding|bleeding won't stop|" +
            "bleeding badly|broke my leg|broken leg|broke his leg|broke her leg|broken arm|open fracture|choking|severe burn|struck by lightning|hit by lightning|seizure|anaphyla|" +
            "bewusstlos|ohnmächtig|atmet nicht|keine atmung|kein puls|herzstillstand|herzinfarkt|blutet stark|starke blutung|hört nicht auf zu bluten|blutung stoppen|bein gebrochen|arm gebrochen|offener bruch|erstickt|verschluckt sich|vom blitz getroffen|krampfanfall|" +
            "bilinci kapalı|bilinçsiz|bilincini kaybetti|bayıldı|nefes almıyor|nefes alamıyor|nabzı yok|kalbi durdu|kalp krizi|çok kanıyor|çok kan kaybediyor|kanama durmuyor|kanamayı|kanaması|şiddetli kanama|bacağı kırıldı|bacağım kırıldı|kolu kırıldı|kolum kırıldı|açık kırık|boğuluyor|yıldırım çarptı|nöbet geçiriyor|" +
            "inconsciente|no respira|sin pulso|paro cardíaco|infarto|sangra mucho|hemorragia|no para de sangrar|pierna rota|brazo roto|se ahoga|se está ahogando|alcanzado por un rayo|" +
            "inconscient|ne respire plus|ne respire pas|arrêt cardiaque|crise cardiaque|saigne beaucoup|hémorragie|jambe cassée|bras cassé|s'étouffe|frappé par la foudre|" +
            "não respira|sem pulso|parada cardíaca|sangrando muito|sangra muito|não para de sangrar|perna quebrada|braço quebrado|engasgad|atingido por um raio|desmaiou|" +
            "без сознания|потерял сознание|потеряла сознание|не дышит|нет пульса|остановка сердца|сильное кровотечение|сильно кровоточит|сильно идёт кровь|сломал ногу|сломал руку|подавился|задыхается|ударила молния|" +
            "昏迷|失去意识|没有呼吸|不呼吸|停止呼吸|没有脉搏|心脏骤停|大出血|血流不止|止血|骨折|窒息|噎住|被雷击|" +
            "बेहोश|साँस नहीं|सांस नहीं|नाड़ी नहीं|दिल का दौरा|बहुत खून|खून नहीं रुक|खून बह|हड्डी टूट|पैर टूट|दम घुट|बिजली गिर|" +
            "অজ্ঞান|শ্বাস নিচ্ছে না|নিঃশ্বাস নিচ্ছে না|হার্ট অ্যাটাক|রক্তপাত|রক্ত পড়|রক্ত বন্ধ|হাড় ভেঙে|পা ভেঙে|দম বন্ধ|বজ্রপাতে আহত|" +
            "فاقد الوعي|فاقدة الوعي|فقد الوعي|لا يتنفس|لا تتنفس|لا نبض|سكتة قلبية|نوبة قلبية|نزيف|ينزف|كسر في|كسرت|يختنق|صعقه البرق|ضربته الصاعقة",
    )

    private val cold = words(
        "hypothermia|hypothermic|frostbite|frostbitten|shivering|freezing to death|fell into the ice|fell through the ice|unterkühl|erfrier|zittert stark|ins eis eingebrochen|hipotermi|donuyor|donmak üzere|titriyor|soğuktan titr|buza düştü|" +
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
            snake.hit(q) && bite.hit(q) -> SNAKE
            eaten.hit(q) && natural -> POISONING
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
