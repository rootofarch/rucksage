package app.rucksage.nature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import app.rucksage.core.tr
import java.io.BufferedReader

/** Beispielfotos (photos.pack) und gefährliche Doppelgänger (similar.tsv) zu den Arten der Artenliste. */
class SpeciesExtras(private val ctx: Context, private val species: () -> List<Species>) {
    class PhotoRef(val offset: Long, val length: Int, val credit: String)

    private val photos: Map<Int, PhotoRef> by lazy { read("nature/photos.tsv", emptyMap()) { parsePhotos(it) } }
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
            val bytes = ctx.assets.openFd("nature/photos.pack").use { fd ->
                fd.createInputStream().use { input ->
                    var left = ref.offset
                    while (left > 0) {
                        val n = input.skip(left)
                        if (n <= 0) return null
                        left -= n
                    }
                    ByteArray(ref.length).also { java.io.DataInputStream(input).readFully(it) }
                }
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

        fun parsePhotos(r: BufferedReader): Map<Int, PhotoRef> {
            val out = HashMap<Int, PhotoRef>()
            r.forEachLine { l ->
                val c = l.split('\t')
                if (c.size >= 4) out[c[0].toInt()] = PhotoRef(c[1].toLong(), c[2].toInt(), c[3])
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
    )

    private fun hit(list: List<String>, name: String) = list.any { if (it.endsWith(' ')) name.startsWith(it) else name == it }

    /** Gefährliche Arten, die zu [name] immer gezeigt werden */
    fun partners(name: String): List<String> = rules.filter { hit(it.harmless, name) }.flatMap { it.partners }

    /** Merkmale für das Paar, in beiden Richtungen; null, wenn keine geprüften vorliegen */
    fun text(a: String, b: String): String? =
        rules.firstOrNull { hit(it.harmless, a) && hit(it.dangerous, b) || hit(it.harmless, b) && hit(it.dangerous, a) }?.text?.invoke()
}
