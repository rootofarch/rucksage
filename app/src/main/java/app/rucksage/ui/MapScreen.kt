@file:OptIn(ExperimentalMaterial3Api::class)

package app.rucksage.ui

import app.rucksage.core.Lang
import app.rucksage.core.tr

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.rucksage.core.AppSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.rucksage.RucksageApp
import app.rucksage.core.formatBytes
import app.rucksage.maps.JobState
import app.rucksage.maps.RegionDef
import app.rucksage.places.Place
import app.rucksage.places.PlaceKind
import app.rucksage.MapFocus
import app.rucksage.maps.DeviceLocation
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/** Visible part of the map (west, south, east, north) for «Current view». */
data class ViewBounds(val west: Double, val south: Double, val east: Double, val north: Double, val zoom: Double)

@Composable
fun MapScreen() {
    var managerOpen by rememberSaveable { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<ViewBounds?>(null) }

    val showFind by RucksageApp.instance.showFind.collectAsState()
    LaunchedEffect(showFind) { if (showFind != null) managerOpen = false }

    if (managerOpen) {
        BackHandler(enabled = LocalTabActive.current) { managerOpen = false }
        MapManager(currentView = bounds, onClose = { managerOpen = false })
    } else {
        OfflineMapView(onOpenManager = { managerOpen = true }, onBounds = { bounds = it })
    }
}

@Composable
private fun OfflineMapView(onOpenManager: () -> Unit, onBounds: (ViewBounds) -> Unit) {
    val lib = RucksageApp.instance.mapLibrary
    val ctx = LocalContext.current
    val files by lib.files.collectAsState()
    val jobs by lib.jobs.collectAsState()
    val version by lib.version.collectAsState()
    val dark = AppSettings.isDark()

    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    val mapView = rememberMapViewWithLifecycle()

    // Emergency places and distribution
    val app = RucksageApp.instance
    val placeSets by app.places.sets.collectAsState()
    val visibleKinds by app.places.visible.collectAsState()
    val focus by app.mapFocus.collectAsState()
    var selectedPlace by remember { mutableStateOf<Place?>(null) }
    var placesMenu by remember { mutableStateOf(false) }
    var lastLoc by remember { mutableStateOf<android.location.Location?>(null) }
    var speciesRegion by remember { mutableStateOf<RegionDef?>(null) }
    var askOnline by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf<app.rucksage.search.SearchHit?>(null) }
    val finds by app.finds.store.finds.collectAsState()
    val findSpecies = rememberFindSpecies(finds)
    val findsVisible = AppSettings.findsOnMap
    val showFind by app.showFind.collectAsState()
    var selectedFind by rememberSaveable { mutableStateOf<Long?>(null) }
    val currentSets by androidx.compose.runtime.rememberUpdatedState(placeSets)

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            map = m
            m.uiSettings.isCompassEnabled = true
            // below the row of buttons, otherwise «What lives here?» covers the compass
            val dp = ctx.resources.displayMetrics.density
            m.uiSettings.setCompassMargins(0, (68 * dp).toInt(), (12 * dp).toInt(), 0)
            m.uiSettings.isAttributionEnabled = true
            m.uiSettings.isLogoEnabled = false
            m.cameraPosition = loadCamera(ctx)
            m.addOnMapClickListener { p ->
                val sp = m.projection.toScreenLocation(p)
                val r = 28f * ctx.resources.displayMetrics.density
                val box = android.graphics.RectF(sp.x - r, sp.y - r, sp.x + r, sp.y + r)
                val find = m.queryRenderedFeatures(box, MapLayers.FINDS).minByOrNull { f ->
                    val g = f.geometry() as? org.maplibre.geojson.Point
                    if (g == null) Double.MAX_VALUE else LatLng(g.latitude(), g.longitude()).distanceTo(p)
                }?.getStringProperty("id")?.toLongOrNull()
                selectedFind = find
                if (find != null) {
                    selectedPlace = null
                    return@addOnMapClickListener true
                }
                val hits = m.queryRenderedFeatures(box, *MapLayers.placeLayerIds)
                val key = hits.firstOrNull()?.getStringProperty("id")
                selectedPlace = key?.let { MapLayers.findPlace(currentSets, it) }
                key != null
            }
            m.cameraPosition.target?.let { t -> app.viewCenter = t.latitude to t.longitude }
            m.addOnCameraIdleListener {
                saveCamera(ctx, m.cameraPosition)
                m.cameraPosition.target?.let { t -> app.viewCenter = t.latitude to t.longitude }
                val b = m.projection.visibleRegion.latLngBounds
                onBounds(ViewBounds(b.getLonWest(), b.getLatSouth(), b.getLonEast(), b.getLatNorth(), m.cameraPosition.zoom))
            }
        }
    }

    // (Re)load the style when maps are added or removed
    val labels = Lang.current.mapLabels
    val net by app.net.collectAsState()
    val online = AppSettings.onlineMap && net.online
    LaunchedEffect(map, version, dark, labels, online) {
        val m = map ?: return@LaunchedEffect
        val url = if (online) "https://tiles.openfreemap.org/styles/${if (dark) "dark" else "liberty"}"
        else "${lib.server.baseUrl}/${if (labels != "de") "$labels/" else ""}style-${if (dark) "dark" else "light"}.json?v=$version"
        m.setStyle(Style.Builder().fromUri(url)) { s -> style = s }
    }

    // Draw the emergency places (after every new style)
    val placesVersion by app.places.version.collectAsState()
    LaunchedEffect(style, placesVersion) {
        val s = style ?: return@LaunchedEffect
        if (!s.isFullyLoaded) return@LaunchedEffect
        try {
            MapLayers.showPlaces(s, "${lib.server.baseUrl}/places.geojson?v=$placesVersion", visibleKinds, dark)
        } catch (e: Exception) {
            android.util.Log.w("MapScreen", "places", e)
        }
    }
    LaunchedEffect(style, visibleKinds) {
        val s = style ?: return@LaunchedEffect
        if (s.isFullyLoaded) MapLayers.setVisible(s, visibleKinds)
    }
    // Saved finds, above everything else
    LaunchedEffect(style, finds, findSpecies, findsVisible, placesVersion) {
        val s = style ?: return@LaunchedEffect
        if (!s.isFullyLoaded) return@LaunchedEffect
        try {
            MapLayers.showFinds(s, if (findsVisible) finds else emptyList()) { f -> findSpecies[f.scientific]?.danger?.isNotBlank() == true || f.risks.isNotEmpty() }
        } catch (e: Exception) {
            android.util.Log.w("MapScreen", "finds", e)
        }
    }
    LaunchedEffect(map, showFind) {
        val m = map ?: return@LaunchedEffect
        val id = showFind ?: return@LaunchedEffect
        app.showFind.value = null
        val p = app.finds.store.get(id)?.place ?: return@LaunchedEffect
        AppSettings.selectFindsOnMap(true)
        selectedPlace = null
        selectedFind = id
        m.cameraPosition = CameraPosition.Builder().target(LatLng(p.lat, p.lon)).zoom(maxOf(m.cameraPosition.zoom, 14.0)).build()
    }
    // Pin of the search hit
    LaunchedEffect(style, pin) {
        val s = style ?: return@LaunchedEffect
        if (!s.isFullyLoaded) return@LaunchedEffect
        val p = pin
        try {
            if (p != null) MapLayers.showPin(s, p.lat, p.lon) else MapLayers.hidePin(s)
        } catch (e: Exception) {
            android.util.Log.w("MapScreen", "pin", e)
        }
    }
    // Colour the distribution of a species and move the map to it
    var fittedFocus by remember { mutableStateOf<MapFocus?>(null) }
    LaunchedEffect(style, focus) {
        val s = style ?: return@LaunchedEffect
        if (!s.isFullyLoaded) return@LaunchedEffect
        val f = focus
        if (f == null) {
            MapLayers.hideRange(s)
            return@LaunchedEffect
        }
        val regions = lib.regions.filter { it.id in f.regionIds }
        MapLayers.showRange(s, regions)
        val m = map
        if (m != null && fittedFocus != f && regions.isNotEmpty()) {
            fittedFocus = f
            val west = regions.minOf { it.area.minLon }.coerceAtLeast(-179.0)
            val east = regions.maxOf { it.area.maxLon }.coerceAtMost(179.0)
            val south = regions.minOf { it.area.minLat }.coerceAtLeast(-80.0)
            val north = regions.maxOf { it.area.maxLat }.coerceAtMost(84.0)
            try {
                val b = org.maplibre.android.geometry.LatLngBounds.from(north, east, south, west)
                m.animateCamera(CameraUpdateFactory.newLatLngBounds(b, (48 * ctx.resources.displayMetrics.density).toInt()))
            } catch (e: Exception) {
                android.util.Log.w("MapScreen", "view", e)
            }
        }
    }

    // --- Eigener Standort ---
    val device = remember { DeviceLocation(ctx) }
    var locStatus by remember { mutableStateOf<String?>(null) }
    var gotFix by remember { mutableStateOf(false) }
    var wantLocation by remember { mutableStateOf(false) }
    var askEnable by remember { mutableStateOf(false) }
    val active = LocalTabActive.current

    fun startLocation() {
        val m = map
        val s = style
        if (m == null || s == null) {
            locStatus = tr("The map is still loading …")
            return
        }
        if (!device.isEnabled()) {
            askEnable = true
            return
        }
        val lc = activateLocation(ctx, m, s) ?: run {
            locStatus = tr("Location cannot be shown.")
            return
        }
        wantLocation = true
        lc.cameraMode = CameraMode.TRACKING
        val last = device.lastKnown()
        if (last != null) {
            lc.forceLocationUpdate(last)
            lastLoc = last
            m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(last.latitude, last.longitude), maxOf(m.cameraPosition.zoom, 14.0)))
        }
        gotFix = false
        locStatus = tr("Finding your location …")
        device.start { loc ->
            try {
                if (lc.isLocationComponentActivated) lc.forceLocationUpdate(loc)
                lastLoc = loc
            } catch (e: Exception) {
                android.util.Log.w("MapScreen", "location", e)
            }
            if (!gotFix) {
                gotFix = true
                locStatus = null
                if (last == null || last.distanceTo(loc) > 200) {
                    m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), maxOf(m.cameraPosition.zoom, 14.0)))
                }
            }
        }
    }

    // No signal after a while: hint
    LaunchedEffect(locStatus, gotFix) {
        if (wantLocation && !gotFix && locStatus != null) {
            kotlinx.coroutines.delay(25_000)
            if (!gotFix) locStatus = tr(
                "No location yet. GPS works best outdoors – it does not need internet.",
            )
        }
    }
    // Measure only while the map is visible (battery)
    LaunchedEffect(active, style) {
        if (!active) device.stop() else if (wantLocation && !device.running && style != null) startLocation()
    }
    DisposableEffect(Unit) { onDispose { device.stop() } }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) startLocation()
        else locStatus = tr("Without permission the app cannot show your location.")
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        // Buttons at the top left: emergency places, «What lives here?»
        Column(Modifier.align(Alignment.TopStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilledTonalIconButton(onClick = { searchOpen = true }) {
                    Icon(Icons.Filled.Search, contentDescription = tr("Search"))
                }
                Box {
                    FilledTonalButton(onClick = { placesMenu = true }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        PlaceIcon(PlaceKind.HOSPITAL, 18)
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Places"))
                    }
                    PlacesMenu(expanded = placesMenu, onDismiss = { placesMenu = false }, onManage = onOpenManager)
                }
                FilledTonalButton(onClick = {
                    val t = map?.cameraPosition?.target
                    val here = lastLoc?.takeIf { (map?.cameraPosition?.zoom ?: 0.0) < 4.0 }
                    val r = when {
                        t != null -> app.atlas.regionAt(t.longitude, t.latitude)
                        here != null -> app.atlas.regionAt(here.longitude, here.latitude)
                        else -> null
                    }
                    if (r != null) speciesRegion = r
                    else locStatus = tr("Move the map so that its centre is inside a country.")
                }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(LeafIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("What lives here?"))
                }
            }
            pin?.let { h ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFC62828))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (h.context.isNotBlank()) Text(h.context, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        IconButton(onClick = { pin = null }) { Icon(Icons.Filled.Close, contentDescription = tr("Close")) }
                    }
                }
            }
            focus?.let { f ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).background(androidx.compose.ui.graphics.Color(0xFF2E9E6A)))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("Distribution: ") + f.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(f.subtitle + tr(" (observations since 2000, GBIF)"), style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { app.mapFocus.value = null }) { Icon(Icons.Filled.Close, contentDescription = tr("Close")) }
                    }
                }
            }
        }

        if (searchOpen) {
            MapSearchPanel(
                center = {
                    val t = map?.cameraPosition?.target
                    (t?.latitude ?: lastLoc?.latitude ?: 47.0) to (t?.longitude ?: lastLoc?.longitude ?: 8.0)
                },
                hasMaps = files.isNotEmpty(),
                onPick = { h ->
                    pin = h
                    searchOpen = false
                    map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(h.lat, h.lon), h.zoom), 900)
                },
                onClose = { searchOpen = false },
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp),
            )
        }

        // not over a find that was just opened from the list
        if (files.isEmpty() && !searchOpen && !online && selectedFind == null) {
            InfoCard(Modifier.align(Alignment.Center).padding(24.dp)) {
                Text(tr("No offline maps yet"), fontWeight = FontWeight.SemiBold)
                Text(
                    tr("Download the world overview and the countries you need. After that the map works without internet."),
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onOpenManager) { Text(tr("Download maps")) }
                if (!AppSettings.onlineMap) TextButton(onClick = { askOnline = true }) { Text(tr("Use the online map")) }
            }
        }

        val running = jobs.firstOrNull { it.state == JobState.DOWNLOADING || it.state == JobState.PLANNING }
        if (running != null) {
            InfoCard(Modifier.align(Alignment.TopCenter).padding(start = 12.dp, end = 12.dp, top = if (focus != null) 150.dp else 64.dp)) {
                Text(
                    (if (running.state == JobState.PLANNING) tr("${running.name}: preparing …") else tr("Loading ${running.name}")) +
                        if (running.parts > 1) tr(" (part ${running.part}/${running.parts})") else "",
                    fontWeight = FontWeight.SemiBold,
                )
                if (running.total > 0) {
                    ProgressBar({ running.progress }, Modifier.fillMaxWidth())
                    Text(tr("${formatBytes(running.done)} of ${formatBytes(running.total)}"), style = MaterialTheme.typography.bodySmall)
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val waiting = jobs.count { it.state == JobState.WAITING }
                if (waiting > 0) Text(tr("Then $waiting more"), style = MaterialTheme.typography.bodySmall)
            }
        }

        selectedPlace?.let { p ->
            PlaceCard(p, lastLoc, onClose = { selectedPlace = null }, modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 72.dp, bottom = 80.dp))
        }
        selectedFind?.let { id ->
            finds.firstOrNull { it.id == id }?.let { f ->
                FindMapCard(f, findSpecies[f.scientific], onClose = { selectedFind = null }, modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 72.dp, bottom = 80.dp))
            }
        }
        speciesRegion?.let { r -> SpeciesListDialog(r) { speciesRegion = null } }

        locStatus?.let { msg ->
            InfoCard(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 72.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (wantLocation && !gotFix && msg == tr("Finding your location …")) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f, fill = false))
                    IconButton(onClick = { locStatus = null }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Close"), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        if (askOnline) OnlineMapDialog { askOnline = false }
        if (askEnable) {
            AlertDialog(
                onDismissRequest = { askEnable = false },
                title = { Text(tr("Location is off")) },
                text = { Text(tr(
                    "Turn on location in the phone settings. GPS also works without internet. The app does not send your location anywhere.",
                )) },
                confirmButton = {
                    TextButton(onClick = {
                        askEnable = false
                        try {
                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        } catch (_: Exception) {}
                    }) { Text(tr("Open settings")) }
                },
                dismissButton = { TextButton(onClick = { askEnable = false }) { Text(tr("Cancel")) } },
            )
        }

        Column(
            Modifier.align(Alignment.BottomEnd).padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallFloatingActionButton(onClick = {
                if (hasLocationPermission(ctx)) startLocation()
                else locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }) { Icon(Icons.Filled.LocationOn, contentDescription = tr("My location")) }
            if (online) androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(50), color = MaterialTheme.colorScheme.errorContainer) {
                TextButton(onClick = { AppSettings.selectOnlineMap(false) }) { Text(tr("Online · turn off"), color = MaterialTheme.colorScheme.onErrorContainer) }
            }
            ExtendedFloatingActionButton(onClick = onOpenManager) { Text(tr("Manage maps")) }
        }
    }
}

@Composable
private fun rememberMapViewWithLifecycle(): MapView {
    val ctx = LocalContext.current
    val mapView = remember { MapView(ctx).apply { onCreate(null) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStop()
            mapView.onDestroy()
        }
    }
    return mapView
}

private fun hasLocationPermission(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Switch on the map's location dot. The positions come from [DeviceLocation], not from MapLibre. */
@SuppressLint("MissingPermission")
private fun activateLocation(ctx: Context, map: MapLibreMap, style: Style): org.maplibre.android.location.LocationComponent? = try {
    val lc = map.locationComponent
    if (!lc.isLocationComponentActivated) {
        lc.activateLocationComponent(
            LocationComponentActivationOptions.builder(ctx, style).useDefaultLocationEngine(false).build()
        )
    }
    lc.isLocationComponentEnabled = true
    lc.renderMode = RenderMode.COMPASS
    lc
} catch (e: Exception) {
    android.util.Log.w("MapScreen", "location", e)
    null
}

private fun loadCamera(ctx: Context): CameraPosition {
    val p = ctx.getSharedPreferences("map", Context.MODE_PRIVATE)
    return CameraPosition.Builder()
        // Ohne gespeicherte Ansicht: ganz Europa
        .target(LatLng(p.getFloat("lat", 50.5f).toDouble(), p.getFloat("lon", 12.0f).toDouble()))
        .zoom(p.getFloat("zoom", 3.3f).toDouble())
        .build()
}

private fun saveCamera(ctx: Context, c: CameraPosition) {
    val t = c.target ?: return
    ctx.getSharedPreferences("map", Context.MODE_PRIVATE).edit()
        .putFloat("lat", t.latitude.toFloat())
        .putFloat("lon", t.longitude.toFloat())
        .putFloat("zoom", c.zoom.toFloat())
        .apply()
}

/** From Android 13 on the progress display needs permission for notifications. */
fun needsNotificationPermission(ctx: Context): Boolean =
    Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
