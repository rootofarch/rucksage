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

    /** Offline search for places, streets and addresses */
    lateinit var search: app.rucksage.search.SearchIndex
        private set

    /** Species list and distribution (loaded when needed) */
    val atlas by lazy { app.rucksage.nature.Atlas(this) { mapLibrary.regions } }

    /** Jetzige Verbindung */
    val net = kotlinx.coroutines.flow.MutableStateFlow(app.rucksage.core.NetState(online = false, metered = false))

    /** Example photos and look-alikes */
    val speciesExtras by lazy { app.rucksage.nature.SpeciesExtras(this, { nature.photos.value.map { nature.photoFile(it) } }) { atlas.species } }

    /** Centre of the map or location (latitude, longitude): order for loading emergency places and the search index */
    @Volatile
    var viewCenter: Pair<Double, Double>? = null

    /** Highlight on the map, e.g. the distribution of a species */
    val mapFocus = kotlinx.coroutines.flow.MutableStateFlow<MapFocus?>(null)

    /** «Take photo» was tapped on the home screen: the «Nature» tab opens the camera */
    val takePhoto = kotlinx.coroutines.flow.MutableStateFlow<PhotoSource?>(null)

    /** Ask to switch to a tab (e.g. "WIKI"). */
    val openTab = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Set when an article from the AI chat should be opened. */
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
        // The map comes from the local server: MapLibre should send requests without internet too
        MapLibre.setConnected(true)
        downloads = Downloads(this, scope)
        wiki = WikiLibrary(this, scope)
        nature = NatureEngine(this, scope, downloads, wiki)
        ai = AiEngine(this, scope, wiki, nature)
        mapLibrary = MapLibrary(this)
        finds = app.rucksage.finds.FindRecorder(this, scope, app.rucksage.finds.FindStore(java.io.File(filesDir, "finds")))
        places = app.rucksage.places.PlacesLibrary(this, scope)
        places.init()
        // Switch from Wi-Fi to mobile data: pause running downloads, do not continue without asking
        app.rucksage.core.NetState.watch(this) { net ->
            this.net.value = net
            downloads.onNetworkChanged(net)
            mapLibrary.onNetworkChanged(net)
        }
        mapLibrary.server.placesFile = places.geoJsonFile
        search = app.rucksage.search.SearchIndex(this)

        // Heavy work in the background so the app starts at once
        wiki.reload() // first loads the Kiwix libraries (~50 MB) in its own thread
        mapLibrary.server.start()
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { mapLibrary.init() }
        // Update the search index when maps are added or removed (own background thread)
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
                    // replace an older edition of the same book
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

        /** null in tests without the app */
        val instanceOrNull: RucksageApp? get() = if (::instance.isInitialized) instance else null
    }
}

enum class PhotoSource { CAMERA, GALLERY }

/** Countries coloured on the map (distribution of a species) */
data class MapFocus(val title: String, val subtitle: String, val regionIds: List<String>)
