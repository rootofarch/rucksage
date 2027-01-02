package app.rucksage.nature

import app.rucksage.core.tr
import app.rucksage.core.Lang

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import app.rucksage.ai.ImagePrep
import app.rucksage.core.DownloadKind
import app.rucksage.core.Downloads
import app.rucksage.core.Storage
import app.rucksage.wiki.RagSource
import app.rucksage.wiki.WikiLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Ein bestimmtes Foto mit Ergebnis (für die Anzeige im Tab «Natur»). */
data class Identification(
    val photo: File,
    /** Weitere Fotos desselben Exemplars (ohne das erste) */
    val more: List<File> = emptyList(),
    val ranking: Ranking? = null,
    val busy: Boolean = true,
    val error: String? = null,
    /** Artikel in der Offline-Bibliothek, nach wissenschaftlichem Namen */
    val articles: Map<String, RagSource> = emptyMap(),
    /** Aufnahmeort des ersten Fotos */
    val latLon: DoubleArray? = null,
    /** Mangel des zuletzt gemachten Fotos */
    val quality: PhotoQuality? = null,
    /** Just taken with the camera (not picked from the gallery) */
    val fromCamera: Boolean = false,
    /** Saved find this result belongs to */
    val savedAs: Long? = null,
)

/**
 * Arterkennung offline: ein Bildmodell macht aus dem Foto einen Vektor, und dieser wird mit der Artentabelle verglichen.
 * Modell und Tabelle gehören zusammen ([Pack]) und werden einmalig heruntergeladen; die Artnamen sind in der App enthalten.
 */
class NatureEngine(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val downloads: Downloads,
    private val wiki: WikiLibrary,
) {
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "nature") }.asCoroutineDispatcher()
    private val prefs = ctx.getSharedPreferences("nature", Context.MODE_PRIVATE)

    val packs: PackList by lazy { PackList.load(ctx) }

    private fun fileOf(f: PackFile) = File(Storage.modelDir(ctx), f.name)
    private fun ok(f: PackFile) = prefs.getBoolean(KEY_OK + f.name, false) && fileOf(f).exists()

    init {
        // bis 0.3 gab es nur das grosse Modell, die Tabelle war in der App
        if (prefs.getBoolean("verified", false)) {
            prefs.edit().remove("verified").putBoolean(KEY_OK + PackList.BIOCLIP.name, true).putString(KEY_WANTED, Pack.FULL.name).apply()
        }
    }

    /** Gewählte Erkennung: wird geladen oder ist schon da */
    private val _wanted = MutableStateFlow(prefs.getString(KEY_WANTED, null)?.let { n -> Pack.entries.firstOrNull { it.name == n } }?.takeIf { it in packs.available })
    val wanted = _wanted.asStateFlow()

    /** Erkennung, die jetzt benutzt wird */
    private val _pack = MutableStateFlow(firstReady())
    val pack = _pack.asStateFlow()

    private val _installed = MutableStateFlow(_pack.value != null)
    val installed = _installed.asStateFlow()

    private val _photos = MutableStateFlow(packs.photos.filter { ok(it) }.map { it.name })

    /** Namen der vorhandenen Foto-Pakete */
    val photos = _photos.asStateFlow()

    private fun ready(p: Pack) = packs.files(p).let { l -> l.isNotEmpty() && l.all { ok(it) } }
    private fun firstReady(): Pack? = (listOfNotNull(_wanted.value) + packs.available).firstOrNull { ready(it) }

    /** Was für [p] noch fehlt, z.B. nach dem Update von 0.3 nur die Artentabelle */
    fun missing(p: Pack): List<PackFile> = packs.files(p).filter { !ok(it) }

    fun photoFile(name: String) = File(Storage.modelDir(ctx), name)

    fun usedBytes(): Long = packs.all.distinctBy { it.name }.sumOf { fileOf(it).let { f -> if (f.exists()) f.length() else 0L } }

    private val _verifying = MutableStateFlow(false)
    val verifying = _verifying.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _current = MutableStateFlow<Identification?>(null)
    val current = _current.asStateFlow()

    private var table: SpeciesTable? = null
    private var plants: SpeciesTable? = null
    private var encoder: Encoder? = null
    private var releaseJob: Job? = null
    private var identifyJob: Job? = null

    init {
        // Download fertig, aber noch nicht geprüft (z.B. App beendet während der Prüfung)
        val open = packs.all.distinctBy { it.name }.filter { fileOf(it).exists() && !ok(it) && !downloads.isDownloading(it.name) }
        if (open.isNotEmpty()) scope.launch { open.forEach { verify(it) } }
    }

    private fun title(f: PackFile) = when (f) {
        in packs.photos -> tr("Beispielfotos", "Example photos")
        PackList.BIOCLIP -> tr("Arterkennung (BioCLIP 2)", "Species recognition (BioCLIP 2)")
        else -> tr("Arterkennung", "Species recognition")
    }

    private fun startDownload(f: PackFile, allowMetered: Boolean) {
        val s = f.sources[prefs.getInt(KEY_MIRROR, 0).mod(f.sources.size)]
        downloads.start(s.url, DownloadKind.MODEL, f.name, title(f), allowMetered)
    }

    fun download(p: Pack, allowMetered: Boolean = false) {
        _error.value = null
        // eine andere, noch nicht fertige Auswahl nicht weiterladen
        _wanted.value?.takeIf { it != p && !ready(it) }?.let { old -> cancelDownloads(packs.files(old)) }
        prefs.edit().putString(KEY_WANTED, p.name).apply()
        _wanted.value = p
        missing(p).forEach { startDownload(it, allowMetered) }
        if (ready(p)) scope.launch { activate() }
    }

    fun downloadPhotos(f: PackFile, allowMetered: Boolean = false) {
        if (!ok(f)) startDownload(f, allowMetered)
    }

    private fun cancelDownloads(files: List<PackFile>) {
        val names = files.map { it.name }
        downloads.active.value.filter { it.fileName in names }.forEach { downloads.cancel(it.id) }
    }

    /** Download abbrechen; eine schon eingerichtete Erkennung bleibt. */
    fun cancelDownload() {
        _wanted.value?.let { cancelDownloads(packs.files(it)) }
        // ohne fertige Erkennung bleibt die Auswahl: dann wird angeboten, was noch fehlt
        val now = _pack.value ?: return
        prefs.edit().putString(KEY_WANTED, now.name).apply()
        _wanted.value = now
    }

    /** Download fehlgeschlagen: nochmals, bei mehreren Quellen von einer anderen. */
    fun retryOtherSource(failed: List<app.rucksage.core.DownloadInfo>, allowMetered: Boolean = false) {
        prefs.edit().putInt(KEY_MIRROR, prefs.getInt(KEY_MIRROR, 0) + 1).apply()
        failed.forEach { d ->
            downloads.cancel(d.id)
            packs.byName(d.fileName)?.let { startDownload(it, allowMetered) }
        }
    }

    fun onDownloaded(fileName: String) {
        packs.byName(fileName)?.let { f -> scope.launch { verify(f) } }
    }

    private suspend fun verify(f: PackFile) {
        val file = fileOf(f)
        if (!file.exists()) return
        _verifying.value = true
        try {
            val hash = withContext(Dispatchers.IO) { sha256(file) }
            if (f.accepts(hash)) {
                prefs.edit().putBoolean(KEY_OK + f.name, true).apply()
                _error.value = null
                if (f in packs.photos) _photos.value = packs.photos.filter { ok(it) }.map { it.name } else activate()
            } else {
                Log.w(TAG, "Prüfsumme stimmt nicht: $hash")
                file.delete()
                prefs.edit().putInt(KEY_MIRROR, prefs.getInt(KEY_MIRROR, 0) + 1).apply()
                _error.value = tr("Die heruntergeladene Datei ist beschädigt oder unvollständig. Bitte nochmals herunterladen.", "The downloaded file is damaged or incomplete. Please download it again.")
            }
        } finally {
            _verifying.value = false
        }
    }

    /** Ist die gewählte Erkennung vollständig, wird sie benutzt und die bisherige gelöscht. */
    private suspend fun activate() {
        val p = _wanted.value ?: return
        if (!ready(p) || _pack.value == p) return
        unload()
        _pack.value = p
        _installed.value = true
        packs.available.filter { it != p }.forEach { remove(packs.files(it)) }
    }

    private suspend fun unload() = withContext(worker) {
        encoder?.close()
        encoder = null
        table = null
        plants = null
        embeddings.clear()
    }

    private fun remove(files: List<PackFile>) {
        val e = prefs.edit()
        files.forEach { f ->
            fileOf(f).delete()
            e.remove(KEY_OK + f.name)
        }
        e.apply()
    }

    fun delete() {
        scope.launch {
            unload()
            packs.available.forEach { remove(packs.files(it)) }
            prefs.edit().remove(KEY_WANTED).apply()
            _wanted.value = null
            _pack.value = null
            _installed.value = false
            _current.value = null
        }
    }

    fun deletePhotos() {
        remove(packs.photos)
        _photos.value = emptyList()
    }

    private fun threads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

    private fun readTable(f: PackFile): SpeciesTable {
        // Die Datei wird direkt eingeblendet: 72 MB ohne Java-Speicher
        val buf = java.io.FileInputStream(fileOf(f)).channel.use { ch -> ch.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0, ch.size()) }
        return ctx.assets.open("nature/species.tsv").bufferedReader(Charsets.UTF_8).use { tsv -> SpeciesTable.read(buf, tsv) }
    }

    private fun loadTable(): SpeciesTable = table ?: run {
        val p = _pack.value!!
        plants = packs.plants(p)?.let { readTable(it) }
        readTable(packs.table(p)).also { table = it }
    }

    private fun loadEncoder(): Encoder = encoder ?: Encoder(fileOf(packs.model(_pack.value!!)).absolutePath, threads()).also { encoder = it }

    /**
     * Land für die Bevorzugung einheimischer Arten: Ort aus dem Foto, sonst letzter bekannter Standort
     * des Handys (ohne neue Messung), sonst das Land, auf das das Handy eingestellt ist.
     */
    private fun regionFor(latLon: DoubleArray?): app.rucksage.maps.RegionDef? {
        val atlas = app.rucksage.RucksageApp.instance.atlas
        latLon?.let { atlas.regionAt(it[1], it[0])?.let { r -> return r } }
        try {
            app.rucksage.maps.DeviceLocation(ctx).lastKnown()?.let { atlas.regionAt(it.longitude, it.latitude)?.let { r -> return r } }
        } catch (e: SecurityException) {
            // keine Erlaubnis für den Standort
        }
        val iso = java.util.Locale.getDefault().country
        return app.rucksage.RucksageApp.instance.mapLibrary.regions.firstOrNull { it.iso.equals(iso, ignoreCase = true) }
    }

    /** Bestimmt die Art auf einem (bereits verkleinerten) Foto. [latLon]: Aufnahmeort, falls bekannt. */
    suspend fun identify(photo: File, topK: Int = 5, latLon: DoubleArray? = null): Ranking = identify(listOf(photo), topK, latLon)

    /** Mehrere Fotos desselben Exemplars: Mittelwert der normierten Bildvektoren (wie in benchmark/5_multi_photo.py). */
    suspend fun identify(photos: List<File>, topK: Int = 5, latLon: DoubleArray? = null): Ranking {
        check(_installed.value) { tr("Arterkennung ist nicht installiert", "Species recognition is not installed") }
        releaseJob?.cancel()
        try {
            return withContext(worker) {
                val t = loadTable()
                val enc = loadEncoder()
                val start = System.currentTimeMillis()
                val emb = meanEmbedding(photos.map { photo -> embeddings.getOrPut(photo.name) { embed(enc, photo) } })
                val region = try { regionFor(latLon) } catch (e: Exception) { null }
                val bonus = region?.let { runCatching { app.rucksage.RucksageApp.instance.atlas.locationBonus(it) }.getOrNull() }
                val r = t.rank(emb, topK, bonus = bonus, plants = plants).copy(region = region?.displayName)
                Log.i(TAG, "Bestimmung in ${System.currentTimeMillis() - start} ms: ${r.top?.species?.scientific}")
                r
            }
        } finally {
            scheduleRelease()
        }
    }

    /** Bildvektoren der aktuellen Fotos, damit ein weiteres Foto nicht alle neu berechnet. Nur im worker benutzen. */
    private val embeddings = object : LinkedHashMap<String, FloatArray>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?) = size > 8
    }

    private fun embed(enc: Encoder, photo: File): FloatArray {
        val bmp = BitmapFactory.decodeFile(photo.absolutePath) ?: error(tr("Das Foto kann nicht gelesen werden", "The photo cannot be read"))
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val w = bmp.width
        val h = bmp.height
        bmp.recycle()
        return enc.embed(Preprocess.toTensor(px, w, h))
    }

    /** Weiteres Foto desselben Exemplars zum aktuellen Ergebnis nehmen (höchstens [MAX_PHOTOS]). */
    fun addPhoto(uri: Uri) {
        val before = _current.value ?: return
        if (before.busy || before.more.size + 1 >= MAX_PHOTOS) return
        identifyJob = scope.launch {
            val photo = withContext(Dispatchers.IO) { runCatching { ImagePrep.prepare(ctx, uri, File(ctx.filesDir, "nature-images")) }.getOrNull() }
            if (photo == null) {
                _error.value = tr("Das Foto konnte nicht geöffnet werden.", "The photo could not be opened.")
                return@launch
            }
            val more = before.more + photo
            _current.value = before.copy(more = more, busy = true, error = null, savedAs = null)
            finish(listOf(before.photo) + more, before.latLon)
        }
    }

    private fun qualityOf(photo: File): PhotoQuality? {
        val b = BitmapFactory.decodeFile(photo.absolutePath) ?: return null
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        return PhotoQuality.check(px, b.width, b.height).also { b.recycle() }
    }

    /** Letzter Fund für die Startseite: Artname (leer bei «Ich weiss es nicht»), Foto liegt in «nature-images». */
    class LastFind(val photo: File, val scientific: String)

    private val _last = MutableStateFlow(
        prefs.getString("lastPhoto", null)?.let { File(it) }?.takeIf { it.exists() }?.let { LastFind(it, prefs.getString("lastName", "").orEmpty()) },
    )
    val last = _last.asStateFlow()

    private fun saveLastFind(photo: File, r: Ranking) {
        val name = if (r.level == Ranking.Level.UNKNOWN) "" else r.top?.species?.scientific.orEmpty()
        prefs.edit().putString("lastPhoto", photo.absolutePath).putString("lastName", name).apply()
        _last.value = LastFind(photo, name)
    }

    private suspend fun finish(photos: List<File>, latLon: DoubleArray?) {
        try {
            val r = identify(photos, latLon = latLon)
            val q = withContext(Dispatchers.Default) { runCatching { qualityOf(photos.last()) }.getOrNull() }
            _current.update { it?.copy(ranking = r, busy = false, quality = q) }
            saveLastFind(photos.first(), r)
            val articles = HashMap<String, RagSource>()
            for (h in r.hits) {
                val s = h.species
                wiki.findArticle(speciesNames(s, Lang.english))?.let { articles[s.scientific] = it }
            }
            _current.update { it?.copy(articles = articles) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "identify", e)
            _current.update { it?.copy(busy = false, error = tr("Die Bestimmung ist fehlgeschlagen: ${e.message}", "Identification failed: ${e.message}")) }
        }
    }

    /** Artenliste und Modell schon laden, wenn der Tab «Natur» geöffnet wird (das erste Foto geht dann schneller). */
    fun prewarm() {
        if (!_installed.value || encoder != null) return
        scope.launch {
            try {
                withContext(worker) {
                    loadTable()
                    loadEncoder()
                }
            } catch (e: Throwable) {
                Log.w(TAG, "prewarm", e)
            } finally {
                scheduleRelease()
            }
        }
    }

    /** Modell nach einer Weile ohne Nutzung wieder aus dem Arbeitsspeicher nehmen. */
    private fun scheduleRelease() {
        releaseJob?.cancel()
        releaseJob = scope.launch {
            delay(RELEASE_AFTER_MS)
            withContext(worker) {
                encoder?.close()
                encoder = null
            }
        }
    }

    /** Foto aus Kamera oder Galerie bestimmen und Artikel dazu suchen (für den Tab «Natur»). */
    fun identifyPhoto(uri: Uri, fromCamera: Boolean = false) {
        identifyJob?.cancel()
        identifyJob = scope.launch {
            val dir = File(ctx.filesDir, "nature-images").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            // Aufnahmeort aus dem Foto (falls die Kamera ihn speichert)
            val latLon: DoubleArray? = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        val ll = FloatArray(2)
                        if (android.media.ExifInterface(input).getLatLong(ll)) doubleArrayOf(ll[0].toDouble(), ll[1].toDouble()) else null
                    }
                } catch (e: Exception) {
                    null
                }
            }
            val photo = withContext(Dispatchers.IO) { runCatching { ImagePrep.prepare(ctx, uri, dir) }.getOrNull() }
            if (photo == null) {
                _current.value = null
                _error.value = tr("Das Foto konnte nicht geöffnet werden.", "The photo could not be opened.")
                return@launch
            }
            _current.value = Identification(photo, latLon = latLon, fromCamera = fromCamera)
            finish(listOf(photo), latLon)
        }
    }

    fun clear() {
        identifyJob?.cancel()
        _current.value = null
    }

    fun markSaved(photo: File, findId: Long?) {
        _current.update { if (it?.photo == photo) it.copy(savedAs = findId) else it }
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
        const val MAX_PHOTOS = 4

        fun meanEmbedding(list: List<FloatArray>): FloatArray {
            if (list.size == 1) return list[0]
            val out = FloatArray(list[0].size)
            for (e in list) {
                var n = 0f
                for (v in e) n += v * v
                n = kotlin.math.sqrt(n).coerceAtLeast(1e-6f)
                for (i in out.indices) out[i] += e[i] / n
            }
            return out
        }

        private const val TAG = "Nature"
        private const val KEY_OK = "ok:"
        private const val KEY_WANTED = "pack"
        private const val KEY_MIRROR = "mirror"
        private const val RELEASE_AFTER_MS = 5 * 60_000L

        fun sha256(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().buffered(1 shl 20).use { input ->
                val buf = ByteArray(1 shl 20)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
