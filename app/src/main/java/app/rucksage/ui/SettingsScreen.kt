package app.rucksage.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.rucksage.RucksageApp
import app.rucksage.core.AppSettings
import app.rucksage.core.Storage
import app.rucksage.core.formatBytes
import app.rucksage.core.tr
import app.rucksage.core.tr
import app.rucksage.core.Language
import app.rucksage.core.Lang
import kotlin.math.abs

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var showConsent by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back")) }
            Text(tr("Settings"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(tr("Appearance"))
            InfoCard {
                Text(tr("Theme"), fontWeight = FontWeight.SemiBold)
                val opts = listOf(
                    AppSettings.Theme.SYSTEM to tr("System"),
                    AppSettings.Theme.LIGHT to tr("Light"),
                    AppSettings.Theme.DARK to tr("Dark"),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    opts.forEachIndexed { i, (t, label) ->
                        SegmentedButton(
                            selected = AppSettings.theme == t,
                            onClick = { AppSettings.select(t) },
                            shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                        ) { Text(label, maxLines = 1) }
                    }
                }
            }
            InfoCard {
                FontSizeSetting()
            }
            InfoCard {
                SwitchRow(
                    title = tr("Dark articles"),
                    text = tr(
                        "Show Wikipedia and other books dark as well when the dark theme is on.",
                    ),
                    checked = AppSettings.darkArticles,
                    onChange = { AppSettings.selectDarkArticles(it) },
                )
                HorizontalDivider()
                SwitchRow(
                    title = tr("Keep screen on"),
                    text = tr(
                        "While the app is open, the screen stays on – handy when following instructions. Uses more battery.",
                    ),
                    checked = AppSettings.keepScreenOn,
                    onChange = { AppSettings.selectKeepScreenOn(it) },
                )
            }

            SectionTitle(tr("Language"))
            InfoCard {
                LanguagePicker(Modifier.fillMaxWidth())
                Text(
                    tr("“Automatic” follows the phone's language."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (Lang.current != Language.DE && Lang.current != Language.EN) {
                    Text(
                        if (Lang.current == Language.TR) tr("Species without a Turkish name are shown in English or with their scientific name. This translation was made with AI and may contain errors.")
                        else tr("The emergency handbook and the species names only exist in German and English, so they are shown in English here. This translation was made with AI and may contain errors."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SectionTitle(tr("Storage"))
            StorageCard()

            SectionTitle(tr("Optional online features"))
            InfoCard {
                val onlineAi = RucksageApp.instance.ai.online
                val aiOn by onlineAi.enabled.collectAsState()
                var askAi by remember { mutableStateOf(false) }
                var askMap by remember { mutableStateOf(false) }
                SwitchRow(
                    title = tr("Online AI (Gemini)"),
                    text = tr("Off: the AI runs only on the phone. On: the chat goes to Google."),
                    checked = aiOn,
                    onChange = { if (it) askAi = true else onlineAi.disable() },
                )
                if (!aiOn && onlineAi.hasKey) TextButton(onClick = { onlineAi.disable(forgetKey = true) }) { Text(tr("Delete the saved key")) }
                HorizontalDivider()
                SwitchRow(
                    title = tr("Online map"),
                    text = tr("Off: only downloaded maps. On: map from OpenFreeMap whenever there is internet."),
                    checked = AppSettings.onlineMap,
                    onChange = { if (it) askMap = true else AppSettings.selectOnlineMap(false) },
                )
                if (askAi) OnlineAiDialog { askAi = false }
                if (askMap) OnlineMapDialog { askMap = false }
            }

            SectionTitle(tr("Privacy"))
            InfoCard {
                Text(
                    tr(
                        "Everything stays on your device: questions to the AI, photos, location and searches are not sent anywhere. " +
                            "The app never contacts anyone. Internet is only needed for downloads you start yourself.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(onlineException(), style = MaterialTheme.typography.bodyMedium)
            }

            SectionTitle(tr("About"))
            InfoCard {
                val ctx = LocalContext.current
                val version = remember {
                    try {
                        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName
                    } catch (e: Exception) {
                        null
                    }
                }
                Text("Rucksage ${version.orEmpty()}", fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { showConsent = true }) { Text(tr("Notice and liability")) }
                TextButton(onClick = { showLicenses = true }) { Text(tr("Sources and licenses")) }
            }
        }
    }
    if (showConsent) ConsentDialog { showConsent = false }
    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(tr("Sources and licenses")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LICENSES.forEach { (name, what) ->
                        Column {
                            Text(name, fontWeight = FontWeight.SemiBold)
                            Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text(tr("Close")) } },
        )
    }
}

private val LICENSES: List<Pair<String, String>>
    get() = listOf(
        "Kiwix (libkiwix, libzim)" to tr("Reading and sharing ZIM files – GPL-3.0"),
        "Wikipedia & Co." to tr("Content of the reference works – mostly CC BY-SA"),
        "MapLibre Native" to "BSD-2-Clause",
        "OpenStreetMap / Protomaps" to tr("Map data © OpenStreetMap contributors – ODbL"),
        "Natural Earth" to tr("Country borders – public domain"),
        tr("Emergency places") to tr("© OpenStreetMap contributors (planet.openstreetmap.org or the Overpass API) – ODbL"),
        tr("Species distribution") to tr("GBIF.org, observations since 2000 – CC BY / CC0 of the respective datasets"),
        "llama.cpp" to tr("Language models on the phone – MIT"),
        "Qwen, Gemma" to tr("Language models – Apache-2.0"),
        "BioCLIP 2 (Imageomics)" to tr("Species recognition – MIT"),
        "iNaturalist, GBIF" to tr("Species list and names"),
        "Wikidata" to tr("Poisonous mushroom notes – CC0"),
        "iNaturalist" to tr("Example photos – CC0, CC BY, CC BY-SA, credit shown with each photo"),
        "WHO/IUIS, DermNet, CAES" to tr("Allergy and skin notes"),
        "OpenFreeMap, OpenMapTiles" to tr("Online map (optional)"),
        "ONNX Runtime" to "MIT",
        "Figtree, Bricolage Grotesque" to "SIL Open Font License 1.1",
        "AndroidX, Jetpack Compose, Kotlin" to "Apache-2.0",
    )

/** The two exceptions from the offline promise */
fun onlineException(): String = tr(
    "Exception: online AI and the online map. Both are off until you turn them on yourself.",
)

private val FONT_LABELS: List<String>
    get() = listOf(tr("Small"), tr("Normal"), tr("Large"), tr("Very large"), tr("Huge"))

@Composable
private fun FontSizeSetting() {
    val steps = AppSettings.FONT_STEPS
    val index = steps.indices.minByOrNull { abs(steps[it] - AppSettings.fontScale) } ?: 1
    var pos by remember(index) { mutableStateOf(index.toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Text size"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(FONT_LABELS[pos.toInt().coerceIn(steps.indices)], color = MaterialTheme.colorScheme.primary)
    }
    Slider(
        value = pos,
        onValueChange = { pos = it },
        onValueChangeFinished = { AppSettings.selectFontScale(steps[pos.toInt().coerceIn(steps.indices)]) },
        valueRange = 0f..(steps.size - 1).toFloat(),
        steps = steps.size - 2,
    )
    Text(
        tr("Applies to the whole app, including articles and the emergency handbook."),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StorageCard() {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val books by app.wiki.books.collectAsState()
    val maps by app.mapLibrary.files.collectAsState()
    val natureInstalled by app.nature.installed.collectAsState()
    val photos by app.nature.photos.collectAsState()
    val rows = remember(books, maps, natureInstalled, photos) {
        val models = Storage.modelDir(ctx).listFiles { f -> f.isFile && f.name.endsWith(".gguf") }?.sumOf { it.length() } ?: 0L
        val nature = app.nature.usedBytes()
        listOf(
            tr("Library") to books.sumOf { it.sizeBytes },
            tr("Maps") to maps.sumOf { it.bytes },
            tr("AI models") to models,
            tr("Species recognition") to nature,
        )
    }
    val free = remember(books, maps) { Storage.freeBytes(ctx) }
    InfoCard {
        rows.forEach { (label, bytes) ->
            Row {
                Text(label, modifier = Modifier.weight(1f))
                Text(if (bytes > 0) formatBytes(bytes) else "–", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider()
        Row {
            Text(tr("Free on the phone"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(formatBytes(free), fontWeight = FontWeight.SemiBold)
        }
        Text(
            tr("You can delete content in each section (Library, Map, Nature, AI)."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
