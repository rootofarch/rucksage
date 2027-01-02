package app.rucksage

import android.app.Application
import app.rucksage.ai.AiEngine
import app.rucksage.core.DownloadKind
import app.rucksage.core.Downloads
import app.rucksage.maps.MapLibrary
import app.rucksage.nature.NatureEngine
import app.rucksage.wiki.WikiLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import org.maplibre.android.MapLibre

class RucksageApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var downloads: Downloads
        private set
    lateinit var wiki: WikiLibrary
        private set
    lateinit var ai: AiEngine
        private set
    lateinit var mapLibrary: MapLibrary
        private set

    lateinit var places: app.rucksage.places.PlacesLibrary
        private set
    lateinit var nature: NatureEngine
        private set

    /** Offline-Suche nach Orten, Strassen, Adressen */
    lateinit var search: app.rucksage.search.SearchIndex
        private set

    /** Artenliste und Verbreitung (bei Bedarf geladen) */
    val atlas by lazy { app.rucksage.nature.Atlas(this) { mapLibrary.regions } }

    /** Jetzige Verbindung */
    val net = kotlinx.coroutines.flow.MutableStateFlow(app.rucksage.core.NetState(online = false, metered = false))

    /** Beispielfotos und Doppelgänger */
    val speciesExtras by lazy { app.rucksage.nature.SpeciesExtras(this, { nature.photos.value.map { nature.photoFile(it) } }) { atlas.species } }

    /** Mitte der Karte bzw. Standort (Breite, Länge): Reihenfolge beim Laden von Notfall-Orten und Suchindex */
    @Volatile
    var viewCenter: Pair<Double, Double>? = null

    /** Auf der Karte hervorheben, z.B. die Verbreitung einer Art */
    val mapFocus = kotlinx.coroutines.flow.MutableStateFlow<MapFocus?>(null)

    /** Auf der Startseite «Foto aufnehmen» getippt: der Tab «Natur» öffnet die Kamera */
    val takePhoto = kotlinx.coroutines.flow.MutableStateFlow<PhotoSource?>(null)

    /** Wechsel zu einem Tab anfordern (z.B. "WIKI"). */
    val openTab = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Wird gesetzt, wenn ein Artikel aus dem KI-Chat geöffnet werden soll. */
    val pendingArticle = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    lateinit var finds: app.rucksage.finds.FindRecorder
        private set

    /** Saved find to show on the map */
    val showFind = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)

    override fun onCreate() {
        super.onCreate()
        instance = this
        app.rucksage.core.Lang.init(this)
        app.rucksage.core.AppSettings.init(this)

        MapLibre.getInstance(this)
        // Die Karte kommt vom lokalen Server: MapLibre soll auch ohne Internet Anfragen stellen
        MapLibre.setConnected(true)
        downloads = Downloads(this, scope)
        wiki = WikiLibrary(this, scope)
        nature = NatureEngine(this, scope, downloads, wiki)
        ai = AiEngine(this, scope, wiki, nature)
        mapLibrary = MapLibrary(this)
        finds = app.rucksage.finds.FindRecorder(this, scope, app.rucksage.finds.FindStore(java.io.File(filesDir, "finds")))
        places = app.rucksage.places.PlacesLibrary(this, scope)
        places.init()
        // Wechsel von WLAN auf mobile Daten: laufende Downloads anhalten, nicht ungefragt weiterladen
        app.rucksage.core.NetState.watch(this) { net ->
            this.net.value = net
            downloads.onNetworkChanged(net)
            mapLibrary.onNetworkChanged(net)
        }
        mapLibrary.server.placesFile = places.geoJsonFile
        search = app.rucksage.search.SearchIndex(this)

        // Schweres im Hintergrund, damit die App sofort startet
        wiki.reload() // lädt zuerst die Kiwix-Bibliotheken (~50 MB) im eigenen Thread
        mapLibrary.server.start()
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { mapLibrary.init() }
        // Suchindex nachführen, wenn Karten dazukommen oder wegfallen (eigener Hintergrund-Thread)
        scope.launch(searchDispatcher) {
            mapLibrary.files.collectLatest { files ->
                kotlinx.coroutines.delay(3000)
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
                val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
                job?.invokeOnCompletion { search.cancel() }
                search.update(files) { viewCenter }
            }
        }
        downloads.ensurePolling()

        scope.launch {
            downloads.finished.collect { info ->
                if (info.kind == DownloadKind.MODEL && info.fileName.startsWith("mmproj")) {
                    ai.enableVision()
                }
                if (info.kind == DownloadKind.MODEL) nature.onDownloaded(info.fileName)
                if (info.kind == DownloadKind.ZIM) {
                    // ältere Ausgabe desselben Werks ersetzen
                    val base = app.rucksage.wiki.Recommendations.baseOf(info.fileName)
                    app.rucksage.core.Storage.zimDir(this@RucksageApp).listFiles { f ->
                        f.name.endsWith(".zim") && f.name != info.fileName &&
                            app.rucksage.wiki.Recommendations.baseOf(f.name) == base
                    }?.forEach { it.delete() }
                    wiki.reload()
                }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val searchDispatcher = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(1)

    companion object {
        lateinit var instance: RucksageApp
            private set

        /** null in Tests ohne App */
        val instanceOrNull: RucksageApp? get() = if (::instance.isInitialized) instance else null
    }
}

enum class PhotoSource { CAMERA, GALLERY }

/** Länder, die auf der Karte eingefärbt werden (Verbreitung einer Art) */
data class MapFocus(val title: String, val subtitle: String, val regionIds: List<String>)
