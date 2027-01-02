package app.rucksage.nature

import android.content.Context
import org.json.JSONObject

/** Eine herunterladbare Datei der Arterkennung. [sources]: Adresse und Prüfsumme, mehrere = Ausweichquellen. */
class PackFile(val name: String, val bytes: Long, val sources: List<Source>) {
    class Source(val url: String, val sha256: String)

    fun accepts(sha256: String) = sources.any { it.sha256 == sha256 }
}

/**
 * Eine der beiden Arterkennungen: Modell und dazu passende Artentabelle.
 * FULL: BioCLIP 2, rund 90 000 Arten. LITE: kleineres Modell, nur Pflanzen und Pilze, für ältere Handys.
 */
enum class Pack { FULL, LITE }

/**
 * Was heruntergeladen werden kann. Name, Grösse und Prüfsumme der eigenen Dateien stehen in assets/nature/packs.json
 * (geschrieben von tools/packs.py); sie liegen im Zweig «packs» des Repos, auf einen festen Stand fixiert.
 */
class PackList(json: String) {
    private val own: Map<String, PackFile>

    init {
        val o = JSONObject(json)
        val base = o.getString("base")
        val files = o.getJSONObject("files")
        own = files.keys().asSequence().associateWith { role ->
            val f = files.getJSONObject(role)
            val name = f.getString("name")
            PackFile(name, f.getLong("bytes"), listOf(PackFile.Source("$base/$name", f.getString("sha256"))))
        }
    }

    private val packs: Map<Pack, List<PackFile>> = buildMap {
        own["full-table"]?.let { put(Pack.FULL, listOfNotNull(BIOCLIP, it, own["full-plants"])) }
        val m = own["lite-model"]
        val t = own["lite-table"]
        if (m != null && t != null) put(Pack.LITE, listOf(m, t))
    }

    val available: List<Pack> get() = Pack.entries.filter { it in packs }

    fun files(p: Pack): List<PackFile> = packs[p].orEmpty()
    fun model(p: Pack): PackFile = files(p)[0]
    fun table(p: Pack): PackFile = files(p)[1]

    /** Genauere Vektoren für Pflanzen und Pilze, nur beim grossen Modell */
    fun plants(p: Pack): PackFile? = files(p).getOrNull(2)
    fun bytes(p: Pack): Long = files(p).sumOf { it.bytes }

    /** Beispielfotos: häufige Arten, dann die übrigen */
    val photos: List<PackFile> = listOfNotNull(own["photos"], own["photos-more"])

    val all: List<PackFile> = packs.values.flatten() + photos

    fun byName(name: String): PackFile? = all.firstOrNull { it.name == name }

    companion object {
        /**
         * Int8-Fassungen des Bild-Teils von BioCLIP 2 (MIT-Lizenz) auf Hugging Face.
         * Auf einen festen Stand fixiert und per Prüfsumme kontrolliert; alle drei wurden gegen
         * das Originalmodell getestet und liefern praktisch dieselben Ergebnisse.
         */
        val BIOCLIP = PackFile(
            "bioclip2-vision-int8.onnx", 307_500_000L,
            listOf(
                PackFile.Source(
                    "https://huggingface.co/chichama/bioclip-2-onnx-int8/resolve/aedd6fb54160bdca757abb027993744604f55323/bioclip2-image-int8.onnx",
                    "fb59cbb9c2b6118b47d74105dad9532151945fc00d02462767c58456534f9f35",
                ),
                PackFile.Source(
                    "https://huggingface.co/fushanbobfan/bioclip2-vitl14-image-onnx/resolve/64ecf34f3565d92945dfd51ebba0cd4341a90cff/bioclip2_vitl14_image_int8.onnx",
                    "c95ddf2d2b5cf6ab18ac34fc341aea1f841235a19100a08323546f83eab26a04",
                ),
                PackFile.Source(
                    "https://huggingface.co/mahan-ym/bioclip-2-quantized/resolve/28df31a338efac8366d66660aed4753a528eae8b/onnx/bioclip2_model_int8.onnx",
                    "6932aadb7f54f33a40ce0d38acf5e867de015eded62632f984d49cd2b1431f3f",
                ),
            ),
        )

        fun load(ctx: Context) = PackList(ctx.assets.open("nature/packs.json").bufferedReader().use { it.readText() })

        /** Empfehlung: das grosse Modell braucht beim Erkennen rund 1 GB Arbeitsspeicher und 400 MB Platz. */
        fun recommend(ramBytes: Long, freeBytes: Long): Pack =
            if (ramBytes >= FULL_RAM && (freeBytes < 0 || freeBytes >= FULL_FREE)) Pack.FULL else Pack.LITE

        // «4 GB» melden sich mit 3,5 bis 3,8 GB
        const val FULL_RAM = 3_400_000_000L
        const val FULL_FREE = 1_500_000_000L
    }
}
