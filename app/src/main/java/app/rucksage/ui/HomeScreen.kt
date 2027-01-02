package app.rucksage.ui

import app.rucksage.core.tr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.rucksage.PhotoSource
import app.rucksage.RucksageApp
import app.rucksage.ai.ImagePrep
import app.rucksage.maps.RegionDef
import app.rucksage.nature.Species
import app.rucksage.core.Storage
import app.rucksage.core.formatBytes

@Composable
fun HomeScreen(onOpen: (Tab) -> Unit) {
    var settings by rememberSaveable { mutableStateOf(false) }
    if (settings) {
        SettingsScreen { settings = false }
        return
    }
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val books by app.wiki.books.collectAsState()
    val mapFiles by app.mapLibrary.files.collectAsState()
    val loaded by app.ai.loadedModel.collectAsState()
    val downloads by app.downloads.active.collectAsState()
    val models = remember(downloads.size, loaded) { app.ai.localModels() }

    // auch neu messen, wenn die App wieder in den Vordergrund kommt
    var resumed by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose {} }
    val free = remember(downloads.size, books.size, mapFiles.size, resumed) { Storage.freeBytes(ctx) }
    val total = remember { Storage.totalBytes(ctx) }

    val recognition by app.nature.installed.collectAsState()
    val onlineAi by app.ai.online.enabled.collectAsState()
    val last by app.nature.last.collectAsState()
    val finds by app.finds.store.finds.collectAsState()
    var findsOpen by rememberSaveable { mutableStateOf(false) }
    var handbook by rememberSaveable { mutableStateOf(false) }
    var speciesOf by remember { mutableStateOf<RegionDef?>(null) }
    var pickCountry by remember { mutableStateOf(false) }
    val lastSpecies by androidx.compose.runtime.produceState<Species?>(null, last) {
        value = last?.scientific?.takeIf { it.isNotEmpty() }?.let { n ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { app.atlas.byScientific(n) }
        }
    }
    val lastPhoto = remember(last) { last?.let { ImagePrep.thumbnail(it.photo.absolutePath, 300)?.asImageBitmap() } }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        HomeContent(
            HomeState(
                recognition = recognition,
                maps = mapFiles.size,
                aiReady = loaded != null || onlineAi || models.isNotEmpty(),
                aiText = when {
                    onlineAi -> tr("Online: Gemini", "Online: Gemini")
                    loaded != null -> tr("Bereit, läuft auf dem Handy", "Ready, runs on the phone")
                    models.isNotEmpty() -> tr("${models.size} Modell(e) heruntergeladen.", "${models.size} model(s) downloaded.")
                    else -> tr("Freiwillig, ab 0,5 GB", "Optional, from 0.5 GB")
                },
                lastPhoto = lastPhoto,
                lastTitle = if (last?.scientific.isNullOrEmpty()) tr("Nicht bestimmt", "Not identified") else lastSpecies?.displayName ?: last?.scientific.orEmpty(),
                lastNote = lastSpecies?.let { if (it.danger.isNotBlank()) it.dangerText else it.groupLabel }.orEmpty(),
                lastSeverity = lastSpecies?.severity ?: Species.Severity.NONE,
                finds = finds.size,
            ),
            HomeActions(
                settings = { settings = true },
                photo = {
                    if (recognition) app.takePhoto.value = PhotoSource.CAMERA
                    onOpen(Tab.NATURE)
                },
                gallery = {
                    app.takePhoto.value = PhotoSource.GALLERY
                    onOpen(Tab.NATURE)
                },
                map = { onOpen(Tab.MAP) },
                species = {
                    val iso = java.util.Locale.getDefault().country
                    val home = app.mapLibrary.regions.firstOrNull { it.iso.equals(iso, ignoreCase = true) }
                    if (home != null) speciesOf = home else pickCountry = true
                },
                handbook = { handbook = true },
                ai = { onOpen(Tab.AI) },
                last = { onOpen(Tab.NATURE) },
                finds = { findsOpen = true },
            ),
        )
        if (findsOpen) FindsDialog { findsOpen = false }
        if (handbook) HandbookDialog { handbook = false }
        speciesOf?.let { r -> SpeciesListDialog(r) { speciesOf = null } }
        if (pickCountry) CountryPicker(tr("Land wählen", "Choose country"), onPick = { speciesOf = it; pickCountry = false }, onDismiss = { pickCountry = false })

        if (downloads.isNotEmpty()) {
            SectionTitle("Downloads")
            InfoCard {
                downloads.forEach { d -> DownloadRow(d) { app.downloads.cancel(d.id) } }
            }
        }

        InfoCard {
            Text(tr("Speicher", "Storage"), fontWeight = FontWeight.SemiBold)
            if (total > 0) {
                ProgressBar({ (1f - free.toFloat() / total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            }
            Text(tr("${formatBytes(free)} frei von ${formatBytes(total)}", "${formatBytes(free)} free of ${formatBytes(total)}"), style = MaterialTheme.typography.bodySmall)
        }

        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                tr("Tipp: Lade alles im WLAN herunter, solange du Internet hast. Danach funktioniert die App komplett offline.", "Tip: download everything over Wi-Fi while you have internet. After that the app works completely offline."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { settings = true }) { Text(tr("Einstellungen, Sprache, Hinweis und Haftung", "Settings, language, notice and liability")) }
    }
}
