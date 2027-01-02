package app.rucksage.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import app.rucksage.RucksageApp
import app.rucksage.ai.ImagePrep
import app.rucksage.core.tr
import app.rucksage.finds.Confidence
import app.rucksage.finds.Find
import app.rucksage.finds.FindExport
import app.rucksage.nature.Identification
import app.rucksage.nature.Species
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Species of all finds (suggestion and possible dangerous ones), looked up off the main thread. */
@Composable
fun rememberFindSpecies(finds: List<Find>): Map<String, Species> {
    val names = remember(finds) { finds.flatMap { listOf(it.scientific) + it.risks }.filter { it.isNotBlank() }.toSet() }
    val map by produceState(emptyMap<String, Species>(), names) {
        value = if (names.isEmpty()) emptyMap() else withContext(Dispatchers.Default) {
            RucksageApp.instance.atlas.species.filter { it.scientific in names }.associateBy { it.scientific }
        }
    }
    return map
}

fun findTitle(f: Find, s: Species?): String =
    if (f.scientific.isBlank()) tr("Nicht bestimmt", "Not identified") else s?.displayName ?: f.scientific

private fun findDate(f: Find): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale(app.rucksage.core.Lang.code)).format(Date(f.time))

private fun confidenceText(f: Find): String = when (f.confidence) {
    Confidence.SURE -> tr("Ziemlich sicher", "Quite sure")
    Confidence.POSSIBLE -> tr("Wahrscheinlich", "Likely")
    Confidence.UNKNOWN -> tr("Ich weiss es nicht", "I do not know")
}

@Composable
private fun rememberFindPhoto(f: Find, side: Int, index: Int = 0): ImageBitmap? {
    val store = RucksageApp.instance.finds.store
    val bmp by produceState<ImageBitmap?>(null, f.id, index, side) {
        value = withContext(Dispatchers.IO) { f.photos.getOrNull(index)?.let { store.photo(it) }?.takeIf { it.exists() }?.let { ImagePrep.thumbnail(it.absolutePath, side)?.asImageBitmap() } }
    }
    return bmp
}

/** One tap on the result screen saves the find; the same place then leads to the map. */
@Composable
fun SaveFindButton(id: Identification) {
    val app = RucksageApp.instance
    val scope = rememberCoroutineScope()
    val finds by app.finds.store.finds.collectAsState()
    val searching by app.finds.searching.collectAsState()
    var saving by remember(id.photo) { mutableStateOf(false) }
    var failed by remember(id.photo) { mutableStateOf(false) }
    var open by remember { mutableStateOf<Long?>(null) }

    fun save() {
        if (saving || id.ranking == null) return
        saving = true
        failed = false
        scope.launch {
            try {
                app.nature.markSaved(id.photo, app.finds.save(id).id)
            } catch (e: Exception) {
                android.util.Log.w("Finds", "save", e)
                failed = true
            } finally {
                saving = false
            }
        }
    }
    // Without the permission the find is saved too, just without a place
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { save() }

    val saved = finds.firstOrNull { it.id == id.savedAs }
    SaveFindContent(
        saved = saved != null,
        saving = saving,
        failed = failed,
        place = when {
            saved?.place != null -> PlaceState.KNOWN
            saved != null && searching == saved.id -> PlaceState.SEARCHING
            else -> PlaceState.NONE
        },
        onSave = {
            if (app.finds.needsDeviceLocation(id) && !app.finds.hasPermission()) permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            else save()
        },
        onMap = { app.showFind.value = saved?.id },
        onOpen = { open = saved?.id },
    )
    open?.let { o -> FindDialog(o) { open = null } }
}

enum class PlaceState { NONE, SEARCHING, KNOWN }

@Composable
fun SaveFindContent(saved: Boolean, saving: Boolean, failed: Boolean, place: PlaceState, onSave: () -> Unit, onMap: () -> Unit, onOpen: () -> Unit) {
    if (!saved) {
        Column {
            Button(onClick = onSave, enabled = !saving, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(tr("Fund speichern", "Save this find"))
            }
            if (failed) Text(tr("Speichern hat nicht geklappt. Ist der Speicher voll?", "Saving did not work. Is the storage full?"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(tr("Fund gespeichert", "Find saved"), fontWeight = FontWeight.SemiBold)
        }
        when (place) {
            PlaceState.SEARCHING -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(tr("Standort wird gesucht …", "Finding your location …"), style = MaterialTheme.typography.bodySmall)
            }
            PlaceState.NONE -> Text(tr("Ohne Ort gespeichert.", "Saved without a place."), style = MaterialTheme.typography.bodySmall)
            PlaceState.KNOWN -> {}
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (place == PlaceState.KNOWN) FilledTonalButton(onClick = onMap) { Text(tr("Auf der Karte", "On the map")) }
            OutlinedButton(onClick = onOpen) { Text(tr("Notiz und Details", "Note and details")) }
        }
    }
}

/** Entry on the Nature tab; hidden until there is something to show. */
@Composable
fun FindsCard() {
    val app = RucksageApp.instance
    val finds by app.finds.store.finds.collectAsState()
    var open by remember { mutableStateOf(false) }
    if (finds.isEmpty() && !app.finds.store.damaged) return
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Meine Funde", "My finds") + " (${finds.size})", fontWeight = FontWeight.SemiBold)
                Text(tr("Nur auf diesem Handy gespeichert.", "Stored on this phone only."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { open = true }) { Text(tr("Öffnen", "Open")) }
        }
    }
    if (open) FindsDialog { open = false }
}

@Composable
fun FindRow(title: String, subtitle: String, note: String, photo: ImageBitmap?, danger: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            if (photo != null) Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (danger.isNotBlank()) Text("⚠ $danger", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Warning for a find: the species itself, or a dangerous one that was also possible. */
private fun dangerOf(f: Find, species: Map<String, Species>): String {
    species[f.scientific]?.takeIf { it.danger.isNotBlank() }?.let { return it.dangerText }
    val risk = f.risks.firstNotNullOfOrNull { species[it] } ?: return ""
    return tr("Auch möglich: ", "Also possible: ") + risk.displayName + " – " + risk.dangerText
}

@Composable
fun FindsDialog(onClose: () -> Unit) {
    val app = RucksageApp.instance
    val finds by app.finds.store.finds.collectAsState()
    val species = rememberFindSpecies(finds)
    var open by remember { mutableStateOf<Long?>(null) }
    var export by remember { mutableStateOf(false) }
    FullDialog(tr("Meine Funde", "My finds"), onClose, actions = {
        if (finds.isNotEmpty()) IconButton(onClick = { export = true }) { Icon(Icons.Filled.Share, contentDescription = tr("Exportieren", "Export")) }
    }) {
        LazyColumn(Modifier.fillMaxSize()) {
            if (app.finds.store.damaged) item {
                Text(
                    tr("Die gespeicherten Funde konnten nicht gelesen werden. Eine Kopie der Datei bleibt erhalten.", "The saved finds could not be read. A copy of the file is kept."),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(20.dp),
                )
            }
            if (finds.isEmpty()) item {
                Text(tr("Noch keine Funde. Bestimme etwas und tippe auf «Fund speichern».", "No finds yet. Identify something and tap “Save this find”."), modifier = Modifier.padding(20.dp))
            }
            items(finds, key = { it.id }) { f ->
                FindRow(
                    findTitle(f, species[f.scientific]),
                    findDate(f) + if (f.place == null) " · " + tr("ohne Ort", "no place") else "",
                    f.note,
                    rememberFindPhoto(f, 240),
                    dangerOf(f, species),
                ) { open = f.id }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
    }
    open?.let { o -> FindDialog(o, onLeave = onClose) { open = null } }
    if (export) ExportDialog(finds, species) { export = false }
}

@Composable
private fun FullDialog(title: String, onClose: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        AppDensity {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        actions()
                        IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = tr("Schliessen", "Close")) }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
fun FindDialog(id: Long, onLeave: () -> Unit = {}, onClose: () -> Unit) {
    val app = RucksageApp.instance
    val store = app.finds.store
    val scope = rememberCoroutineScope()
    val finds by store.finds.collectAsState()
    val searching by app.finds.searching.collectAsState()
    val f = finds.firstOrNull { it.id == id }
    if (f == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val species = rememberFindSpecies(remember(f.scientific, f.risks) { listOf(f) })
    val s = species[f.scientific]
    var note by remember(id) { mutableStateOf(f.note) }
    var detail by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun saveNote() {
        val text = note.trim()
        if (text != store.get(id)?.note) app.scope.launch(Dispatchers.IO) { runCatching { store.update(id) { it.copy(note = text) } } }
    }
    // Save while typing, so a closed app does not lose the note
    LaunchedEffect(note) {
        delay(600)
        saveNote()
    }
    fun close() {
        saveNote()
        onClose()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) app.finds.locate(id) }

    FullDialog(findTitle(f, s), { close() }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (f.photos.size == 1) {
                rememberFindPhoto(f, 900)?.let { Image(it, contentDescription = tr("Foto", "Photo"), contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) }
            } else LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(f.photos.size) { i ->
                    Box(Modifier.size(240.dp).clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        rememberFindPhoto(f, 600, i)?.let { Image(it, contentDescription = tr("Foto", "Photo"), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
            dangerOf(f, species).takeIf { it.isNotBlank() }?.let {
                Text("⚠ $it", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
            Column {
                if (f.scientific.isNotBlank()) Text(f.scientific, fontStyle = FontStyle.Italic)
                Text(
                    tr("Vorschlag der App: ", "The app's suggestion: ") + confidenceText(f) + if (f.scientific.isBlank()) "" else " (${percent(f.probability)})",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(findDate(f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (s != null) TextButton(onClick = { detail = true }) { Text(tr("Mehr zur Art", "More about it")) }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(2000) },
                label = { Text(tr("Notiz", "Note")) },
                placeholder = { Text(tr("Zum Beispiel: am Bach, unter Buchen", "For example: by the stream, under beech trees")) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            InfoCard {
                val p = f.place
                Text(tr("Ort", "Place"), fontWeight = FontWeight.SemiBold)
                if (p == null) Text(
                    if (searching == id) tr("Standort wird gesucht …", "Finding your location …")
                    else tr("Kein Ort gespeichert.", "No place saved."),
                    style = MaterialTheme.typography.bodySmall,
                ) else Text(
                    "%.5f, %.5f".format(Locale.ROOT, p.lat, p.lon) + if (p.accuracy > 0) " (± ${Math.round(p.accuracy)} m)" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (p != null) Button(onClick = {
                    app.showFind.value = id
                    close()
                    onLeave()
                }) { Text(tr("Auf der Karte zeigen", "Show on the map")) }
                else if (searching != id) OutlinedButton(onClick = {
                    if (app.finds.hasPermission()) app.finds.locate(id)
                    else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }) { Text(tr("Ich stehe gerade dort", "I am standing there now")) }
                if (p != null) TextButton(onClick = { scope.launch(Dispatchers.IO) { runCatching { store.update(id) { it.copy(place = null) } } } }) { Text(tr("Ort entfernen", "Remove the place")) }
            }
            TextButton(onClick = { confirmDelete = true }) { Text(tr("Fund löschen", "Delete this find"), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (detail && s != null) SpeciesDetailDialog(s, onClose = { detail = false }, onLeave = { close(); onLeave() })
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tr("Fund löschen?", "Delete this find?")) },
        text = { Text(tr("Foto, Notiz und Ort werden vom Handy gelöscht. Das lässt sich nicht rückgängig machen.", "The photo, note and place are deleted from the phone. This cannot be undone.")) },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                app.scope.launch(Dispatchers.IO) { runCatching { store.delete(id) } }
            }) { Text(tr("Löschen", "Delete")) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

@Composable
fun FindMapCard(f: Find, s: Species?, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    InfoCard(modifier) {
        Row(Modifier.clickable { open = true }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            rememberFindPhoto(f, 200)?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp))) }
            Column(Modifier.weight(1f)) {
                Text(findTitle(f, s), fontWeight = FontWeight.SemiBold, maxLines = 2)
                if (s != null && s.danger.isNotBlank()) Text("⚠ " + s.dangerText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2)
                Text(findDate(f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = tr("Schliessen", "Close")) }
        }
        TextButton(onClick = { open = true }) { Text(tr("Notiz und Details", "Note and details")) }
    }
    if (open) FindDialog(f.id) { open = false }
}

@Composable
private fun ExportDialog(finds: List<Find>, species: Map<String, Species>, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val placed = finds.count { it.place != null }

    fun run(format: FindExport.Format) {
        busy = true
        scope.launch {
            try {
                shareFinds(ctx, format, finds, species)
                onClose()
            } catch (e: Exception) {
                android.util.Log.w("Finds", "export", e)
                Toast.makeText(ctx, tr("Der Export hat nicht geklappt.", "The export did not work."), Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Funde exportieren", "Export finds")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tr("Die Datei enthält die genauen Orte. Gib die Fundorte seltener oder geschützter Arten nicht öffentlich weiter.", "The file contains the exact places. Do not publish where rare or protected species grow or live."),
                    style = MaterialTheme.typography.bodyMedium,
                )
                FilledTonalButton(enabled = !busy && placed > 0, onClick = { run(FindExport.Format.GPX) }, modifier = Modifier.fillMaxWidth()) { Text(tr("GPX für Karten-Apps", "GPX for map apps") + " ($placed)") }
                FilledTonalButton(enabled = !busy, onClick = { run(FindExport.Format.GEOJSON) }, modifier = Modifier.fillMaxWidth()) { Text(tr("GeoJSON für GIS", "GeoJSON for GIS") + " (${finds.size})") }
                FilledTonalButton(enabled = !busy, onClick = { run(FindExport.Format.ZIP) }, modifier = Modifier.fillMaxWidth()) { Text(tr("ZIP mit Fotos", "ZIP with photos") + " (${finds.size})") }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Abbrechen", "Cancel")) } },
    )
}

private suspend fun shareFinds(ctx: Context, format: FindExport.Format, finds: List<Find>, species: Map<String, Species>) {
    val store = RucksageApp.instance.finds.store
    val file = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val day = FindExport.iso(System.currentTimeMillis()).take(10)
        File(dir, "rucksage-finds-$day.${format.ext}").also { f ->
            f.outputStream().buffered().use { FindExport.write(format, finds, { findTitle(it, species[it.scientific]) }, store::photo, it) }
        }
    }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType(format.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri(file.name, uri)
    ctx.startActivity(Intent.createChooser(send, tr("Funde exportieren", "Export finds")))
}
