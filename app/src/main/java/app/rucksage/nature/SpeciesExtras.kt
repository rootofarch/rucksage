package app.rucksage.nature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import app.rucksage.core.tr
import java.io.BufferedReader
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/** Beispielfotos (herunterladbare Foto-Pakete) und gefährliche Doppelgänger (similar.tsv) zu den Arten der Artenliste. */
class SpeciesExtras(private val ctx: Context, private val packs: () -> List<File>, private val species: () -> List<Species>) {
    class PhotoRef(val file: File, val offset: Long, val length: Int, val credit: String)

    private var loaded: List<File> = emptyList()
    private var index: Map<Int, PhotoRef> = emptyMap()

    /** Verzeichnis aller vorhandenen Pakete; neu gelesen, wenn eines dazukommt oder wegfällt */
    private val photos: Map<Int, PhotoRef>
        @Synchronized get() {
            val now = packs()
            if (now != loaded) {
                index = now.reversed().fold(HashMap()) { m, f -> m.apply { putAll(runCatching { readIndex(f) }.getOrDefault(emptyMap())) } }
                loaded = now
                cache.evictAll()
            }
            return index
        }
    private val similar: Map<Int, List<Int>> by lazy { read("nature/similar.tsv", emptyMap()) { parseSimilar(it) } }
    private val cache = LruCache<Int, Bitmap>(24)

    private fun <T> read(asset: String, fallback: T, f: (BufferedReader) -> T): T = try {
        ctx.assets.open(asset).bufferedReader().use(f)
    } catch (e: Exception) {
        Log.w("SpeciesExtras", asset, e)
        fallback
    }

    fun credit(s: Species): String? = photos[s.index]?.credit

    /** Blockierend – nicht im UI-Thread aufrufen */
    fun photo(s: Species): Bitmap? {
        cache.get(s.index)?.let { return it }
        val ref = photos[s.index] ?: return null
        return try {
            val bytes = RandomAccessFile(ref.file, "r").use { f ->
                f.seek(ref.offset)
                ByteArray(ref.length).also { f.readFully(it) }
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cache.put(s.index, it) }
        } catch (e: Exception) {
            Log.w("SpeciesExtras", "Foto ${s.scientific}", e)
            null
        }
    }

    /** Gefährliche Arten, mit denen [s] verwechselt wird. Blockierend. */
    fun lookalikes(s: Species): List<Species> {
        val all = species()
        val known = similar[s.index].orEmpty().mapNotNull { all.getOrNull(it) }
        val rules = Distinguish.partners(s.scientific).mapNotNull { name -> all.firstOrNull { it.scientific == name } }
        return (rules + known).distinctBy { it.index }.filter { it.index != s.index && it.danger.isNotBlank() }.take(MAX)
    }

    companion object {
        const val MAX = 4

        /** Aufbau: «RKPH», Länge des Verzeichnisses (int, little endian), Verzeichnis (gzip: Art, Ort, Länge, Urheber), WebP-Dateien */
        fun readIndex(file: File): Map<Int, PhotoRef> {
            val out = HashMap<Int, PhotoRef>()
            RandomAccessFile(file, "r").use { f ->
                val head = ByteArray(8).also { f.readFully(it) }
                require(String(head, 0, 4, Charsets.US_ASCII) == "RKPH")
                val n = ByteBuffer.wrap(head, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val packed = ByteArray(n).also { f.readFully(it) }
                GZIPInputStream(packed.inputStream()).bufferedReader().forEachLine { l ->
                    val c = l.split('\t')
                    if (c.size >= 4) out[c[0].toInt()] = PhotoRef(file, 8L + n + c[1].toLong(), c[2].toInt(), c[3])
                }
            }
            return out
        }

        fun parseSimilar(r: BufferedReader): Map<Int, List<Int>> {
            val out = HashMap<Int, List<Int>>()
            r.forEachLine { l ->
                val (a, b) = l.split('\t').takeIf { it.size == 2 } ?: return@forEachLine
                out[a.toInt()] = b.split(',').map { it.toInt() }
            }
            return out
        }
    }
}

/**
 * Unterscheidungsmerkmale für häufige, gefährliche Verwechslungen. Bewusst wenige Paare: nur solche, für die es
 * übereinstimmende Quellen gibt (Liste in tools/nature/README.md). Keine Anleitung zum Essen.
 */
object Distinguish {
    private class Rule(val harmless: List<String>, val dangerous: List<String>, val partners: List<String>, val text: () -> String)

    private val rules = listOf(
        Rule(
            listOf("Lactarius deliciosus", "Lactarius deterrimus", "Lactarius salmonicolor", "Lactarius sanguifluus", "Lactarius semisanguifluus"),
            listOf("Lactarius torminosus"), listOf("Lactarius torminosus"),
        ) {
            tr("Blutreizker und Edelreizker geben beim Anschneiden karottenroten bis weinroten Milchsaft ab. Der Zottige oder Birkenmilchling hat weisslichen Saft und einen wollig behaarten Hutrand.",
                "Saffron milkcaps bleed carrot-orange to wine-red milk when cut. The woolly milkcap has whitish milk and a woolly, hairy cap edge.")
        },
        Rule(listOf("Cantharellus "), listOf("Omphalotus "), listOf("Omphalotus olearius", "Omphalotus illudens")) {
            tr("Pfifferlinge haben stumpfe Leisten, die am Stiel herablaufen, und wachsen meist einzeln aus dem Boden. Ölbaumpilze haben dünne, scharfe Lamellen und wachsen in Büscheln an Holz oder vergrabenen Wurzeln.",
                "Chanterelles have blunt ridges that run down the stem and mostly grow singly from the soil. Jack-o'-lantern mushrooms have thin, sharp gills and grow in clusters on wood or buried roots.")
        },
        Rule(
            listOf("Agaricus "), listOf("Amanita phalloides", "Amanita virosa", "Amanita verna", "Amanita bisporigera", "Amanita ocreata"),
            listOf("Amanita phalloides", "Amanita virosa"),
        ) {
            tr("Champignons haben rosa, später braune Lamellen und keine Hülle am Stielgrund. Knollenblätterpilze behalten weisse Lamellen und stecken in einer sackartigen Hülle, oft im Boden verborgen: Stiel ganz ausgraben. Ganz junge Pilze lassen sich so nicht sicher unterscheiden.",
                "Field mushrooms have pink, later brown gills and no cup at the base of the stem. Death caps and destroying angels keep white gills and have a sack-like cup at the base, often hidden in the soil: dig out the whole stem. Very young mushrooms cannot be told apart safely this way.")
        },
        Rule(listOf("Agaricus campestris", "Agaricus arvensis"), listOf("Agaricus xanthodermus"), listOf("Agaricus xanthodermus")) {
            tr("Der Karbol-Champignon wird dort, wo man den Hut reibt, schnell leuchtend gelb.",
                "The yellow stainer quickly turns bright yellow where the cap is rubbed.")
        },
        Rule(listOf("Morchella "), listOf("Gyromitra "), listOf("Gyromitra esculenta")) {
            tr("Morcheln haben einen Hut mit Gruben und Rippen wie Bienenwaben und sind innen durchgehend hohl. Lorcheln sind gewunden wie ein Gehirn und innen gekammert oder gefüllt.",
                "True morels have a cap with pits and ridges like a honeycomb and are hollow all the way through. False morels are folded like a brain and are chambered or stuffed inside.")
        },
        Rule(listOf("Allium ursinum"), listOf("Convallaria majalis", "Colchicum autumnale"), listOf("Colchicum autumnale", "Convallaria majalis")) {
            tr("Bärlauchblätter riechen beim Zerreiben nach Knoblauch, Maiglöckchen und Herbstzeitlose nicht. Der Geruch bleibt an den Fingern haften: jedes Blatt einzeln prüfen und im Zweifel stehen lassen.",
                "Wild garlic leaves smell of garlic when rubbed, lily of the valley and autumn crocus do not. The smell stays on your fingers: check every leaf separately and leave it if in doubt.")
        },
        Rule(listOf("Armillaria "), listOf("Galerina marginata"), listOf("Galerina marginata")) {
            tr("Hallimasche streuen weisses Sporenpulver, oft als Belag auf den unteren Hüten zu sehen, und haben Schüppchen in der Hutmitte. Der Gifthäubling hat einen glatten Hut und rostbraunes Sporenpulver. Beide wachsen büschelig an Holz: jeden Pilz einzeln prüfen.",
                "Honey mushrooms drop white spore powder, often seen as a dusting on the lower caps, and have small scales in the centre of the cap. The funeral bell has a smooth cap and rusty brown spore powder. Both grow in clusters on wood: check every single mushroom.")
        },
        Rule(listOf("Daucus carota"), listOf("Conium maculatum"), listOf("Conium maculatum")) {
            tr("Die Wilde Möhre hat behaarte Stängel ohne Flecken. Der Gefleckte Schierling hat kahle, hohle Stängel mit purpurroten Flecken. Bei jungen Pflanzen sind die Flecken schwach und leicht zu übersehen.",
                "Wild carrot has hairy stems without spots. Poison hemlock has hairless, hollow stems with purple spots. On young plants the spots are faint and easy to miss.")
        },
        Rule(listOf("Amanita rubescens"), listOf("Amanita pantherina"), listOf("Amanita pantherina")) {
            tr("Der Perlpilz wird an verletzten Stellen rosa bis rot, und sein Ring ist oben gerieft. Der Pantherpilz bleibt weiss, sein Ring ist glatt, und die Flocken auf dem Hut sind reinweiss.",
                "The blusher turns pink to red where it is damaged, and its ring is grooved on top. The panther cap stays white, its ring is smooth and the flecks on its cap are pure white.")
        },
        Rule(listOf("Macrolepiota "), listOf("Chlorophyllum molybdites"), listOf("Chlorophyllum molybdites")) {
            tr("Der Parasol hat einen Stiel mit Schlangenhautmuster und weisses Sporenpulver. Der Grünsporschirmling hat einen glatten Stiel und grünes Sporenpulver. Seine Lamellen werden erst im Alter grün.",
                "The parasol has a snakeskin pattern on its stem and white spore powder. The green-spored parasol has a smooth stem and green spore powder. Its gills turn green only with age.")
        },
        Rule(listOf("Chlorophyllum rhacodes", "Chlorophyllum olivieri", "Chlorophyllum brunneum"), listOf("Chlorophyllum molybdites"), listOf("Chlorophyllum molybdites")) {
            tr("Sicher trennt sie nur das Sporenpulver: weiss bis cremefarben beim Safranschirmling, grün beim Grünsporschirmling. Die Lamellen werden erst im Alter grün. Ein Foto reicht dafür nicht.",
                "Only the spore powder separates them reliably: white to cream in the shaggy parasol, green in the green-spored parasol. The gills turn green only with age. A photo is not enough for this.")
        },
        Rule(listOf("Symphytum "), listOf("Digitalis purpurea"), listOf("Digitalis purpurea")) {
            tr("Beinwellblätter haben einen glatten Rand, Fingerhutblätter sind fein gezähnt. Vor der Blüte sind beide sehr schwer zu unterscheiden. Auch Beinwell kann die Leber schädigen: aus keinem von beiden Tee machen.",
                "Comfrey leaves have a smooth edge, foxglove leaves are finely toothed. Before flowering the two are very hard to tell apart. Comfrey can harm the liver too: do not make tea from either.")
        },
        Rule(listOf("Vaccinium myrtillus"), listOf("Atropa bella-donna"), listOf("Atropa bella-donna")) {
            tr("Heidelbeeren glänzen nicht und wachsen an einem niedrigen Strauch von höchstens 60 cm. Die Tollkirsche wird bis zu 2 m hoch, ihre schwarzen Beeren glänzen. Schon wenige davon können töten.",
                "Bilberries are not shiny and grow on a low shrub of at most 60 cm. Deadly nightshade grows up to 2 m tall and its black berries are glossy. Just a few of them can kill.")
        },
        Rule(listOf("Sambucus nigra"), listOf("Sambucus ebulus"), listOf("Sambucus ebulus")) {
            tr("Der Schwarze Holunder ist ein verholzter Strauch oder kleiner Baum mit hängenden Beerendolden. Der Zwergholunder verholzt nicht, wird etwa 1,5 m hoch, und seine Beerendolden stehen aufrecht.",
                "Black elder is a woody shrub or small tree with hanging clusters of berries. Dwarf elder is not woody, grows to about 1.5 m, and its clusters of berries stand upright.")
        },
        Rule(listOf("Gentiana lutea"), listOf("Veratrum album", "Veratrum lobelianum"), listOf("Veratrum album")) {
            tr("Beim Gelben Enzian stehen sich die Blätter am Stängel paarweise gegenüber. Beim Weissen Germer sitzen sie abwechselnd am Stängel und sind unten behaart. Vor der Blüte werden beide leicht verwechselt.",
                "On yellow gentian the stem leaves sit in opposite pairs. On white hellebore they alternate along the stem and are hairy underneath. Before flowering the two are easily confused.")
        },
        Rule(listOf("Pleurotus ostreatus", "Pleurotus pulmonarius", "Pleurotus populinus"), listOf("Pleurocybella porrigens"), listOf("Pleurocybella porrigens")) {
            tr("Austernseitlinge haben dickes Fleisch und wachsen fast immer an Laubholz. Der Ohrförmige Seitling hat sehr dünnes, biegsames Fleisch und wächst an Nadelholz.",
                "Oyster mushrooms have thick flesh and almost always grow on broadleaf wood. Angel wings have very thin, pliable flesh and grow on conifer wood.")
        },
    )

    private fun hit(list: List<String>, name: String) = list.any { if (it.endsWith(' ')) name.startsWith(it) else name == it }

    /** Gefährliche Arten, die zu [name] immer gezeigt werden */
    fun partners(name: String): List<String> = rules.filter { hit(it.harmless, name) }.flatMap { it.partners }

    /** Merkmale für das Paar, in beiden Richtungen; null, wenn keine geprüften vorliegen */
    fun text(a: String, b: String): String? =
        rules.firstOrNull { hit(it.harmless, a) && hit(it.dangerous, b) || hit(it.harmless, b) && hit(it.dangerous, a) }?.text?.invoke()
}
