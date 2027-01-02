package app.rucksage.finds

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Saved finds: one JSON file plus a folder with the photos, all in the app's private storage.
 * Nothing is sent anywhere; the only way out is an export the user starts.
 */
class FindStore(private val dir: File) {
    private val file = File(dir, "finds.json")
    private val photoDir = File(dir, "photos")
    private val _finds = MutableStateFlow<List<Find>>(emptyList())

    /** Newest first */
    val finds: StateFlow<List<Find>> = _finds

    /** true if the file exists but could not be read. It is then kept and not overwritten. */
    var damaged = false
        private set

    init {
        load()
    }

    private fun load() {
        // Written to a second file and then renamed, so a crash while writing leaves the old one complete
        if (!file.exists()) return
        try {
            val a = JSONObject(file.readText()).getJSONArray("finds")
            _finds.value = (0 until a.length()).mapNotNull { i -> runCatching { Find.fromJson(a.getJSONObject(i)) }.getOrNull() }.sortedByDescending { it.time }
        } catch (e: Exception) {
            damaged = true
            file.copyTo(File(dir, "finds-damaged.json"), overwrite = true)
        }
    }

    fun photo(name: String) = File(photoDir, name)
    fun photo(f: Find): File? = f.photos.firstOrNull()?.let { photo(it) }?.takeIf { it.exists() }

    fun get(id: Long): Find? = _finds.value.firstOrNull { it.id == id }

    /** Copies the photos first and only then adds the record, so a record never points to missing photos. */
    @Synchronized
    fun add(photos: List<File>, time: Long, make: (id: Long, names: List<String>) -> Find): Find {
        photoDir.mkdirs()
        var id = time
        while (get(id) != null) id++
        val names = photos.mapIndexed { i, src -> "$id-$i.jpg".also { src.copyTo(photo(it), overwrite = true) } }
        val find = make(id, names)
        write((_finds.value + find).sortedByDescending { it.time })
        return find
    }

    @Synchronized
    fun update(id: Long, change: (Find) -> Find) {
        if (get(id) == null) return
        val list = _finds.value.map { if (it.id == id) change(it) else it }
        if (list != _finds.value) write(list)
    }

    @Synchronized
    fun delete(id: Long) {
        val f = get(id) ?: return
        write(_finds.value - f)
        f.photos.forEach { photo(it).delete() }
    }

    private fun write(list: List<Find>) {
        dir.mkdirs()
        val tmp = File(dir, "finds.json.new")
        tmp.outputStream().use { out ->
            out.write(JSONObject().put("version", 1).put("finds", JSONArray(list.map { it.toJson() })).toString().toByteArray())
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) throw java.io.IOException("finds.json")
        _finds.value = list
    }
}
