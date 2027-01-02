package app.rucksage.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.rucksage.RucksageApp
import app.rucksage.core.Storage
import app.rucksage.core.formatBytes
import app.rucksage.core.tr
import app.rucksage.nature.Pack
import app.rucksage.nature.PackList

/** Was das Handy hat, für die Empfehlung */
data class DeviceFacts(val ram: Long, val free: Long) {
    val recommended: Pack get() = PackList.recommend(ram, free)

    companion object {
        fun of(ctx: Context): DeviceFacts {
            val m = ActivityManager.MemoryInfo()
            ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(m)
            return DeviceFacts(m.totalMem, Storage.freeBytes(ctx))
        }
    }
}

private val Pack.label: String get() = if (this == Pack.FULL) tr("Voll", "Full") else tr("Lite", "Lite")

private val Pack.about: String
    get() = when (this) {
        Pack.FULL -> tr("Rund 90 000 Pflanzen, Pilze und Tiere. Am genauesten.", "About 90,000 plants, fungi and animals. The most accurate.")
        Pack.LITE -> tr("Nur Pflanzen und Pilze, rund 38 000 Arten. Klein und schnell, auf älteren Handys besser. Etwas weniger genau.",
            "Plants and fungi only, about 38,000 species. Small and fast, better on older phones. Somewhat less accurate.")
    }

/** Auswahl zwischen den Erkennungen; die Empfehlung ist gekennzeichnet, aber nicht bevorzugt dargestellt. */
@Composable
fun PackChoice(options: List<Pair<Pack, Long>>, selected: Pack, recommended: Pack?, onSelect: (Pack) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (p, bytes) ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (p == selected) 2.dp else 1.dp, if (p == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().selectable(p == selected, role = Role.RadioButton) { onSelect(p) },
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    RadioButton(selected = p == selected, onClick = null)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(p.label + " · " + formatBytes(bytes), fontWeight = FontWeight.SemiBold)
                        Text(p.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p == recommended) Text(
                            tr("Empfohlen für dein Handy", "Recommended for your phone"),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

private fun spaceProblem(free: Long, need: Long): List<String> = if (free in 0 until need + 200_000_000) listOf(
    tr("Nur noch ${formatBytes(free)} frei, gebraucht werden ${formatBytes(need)}. Trotzdem versuchen?",
        "Only ${formatBytes(free)} free, ${formatBytes(need)} needed. Try anyway?"),
) else emptyList()

/** Laufende Downloads der gewählten Erkennung; false, wenn keine laufen */
@Composable
private fun packProgress(): Boolean {
    val app = RucksageApp.instance
    val wanted by app.nature.wanted.collectAsState()
    val verifying by app.nature.verifying.collectAsState()
    val downloads by app.downloads.active.collectAsState()
    val gate = rememberDownloadGate()
    val names = wanted?.let { p -> app.nature.packs.files(p).map { it.name } }.orEmpty()
    val mine = downloads.filter { it.fileName in names }
    if (mine.isEmpty() && !verifying) return false
    mine.forEach { d -> DownloadRow(d, canRetry = false) { app.nature.cancelDownload() } }
    val failed = mine.filter { it.failed }
    if (failed.isNotEmpty()) FilledTonalButton(onClick = {
        gate.request(failed.sumOf { app.nature.packs.byName(it.fileName)?.bytes ?: 0 }) { app.nature.retryOtherSource(failed, it) }
    }) { Text(tr("Nochmals versuchen", "Try again")) }
    if (verifying) Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text(tr("Download wird geprüft …", "Checking download …"), style = MaterialTheme.typography.bodySmall)
    }
    return true
}

/** Tab «Natur» ohne Erkennung: auswählen und laden, oder nach einem Update das Fehlende nachladen */
@Composable
fun PackSetupCard() {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val gate = rememberDownloadGate()
    val error by app.nature.error.collectAsState()
    val wanted by app.nature.wanted.collectAsState()
    val facts = remember { DeviceFacts.of(ctx) }
    val packs = app.nature.packs
    var choice by rememberSaveable { mutableStateOf(facts.recommended.takeIf { it in packs.available } ?: packs.available.first()) }
    InfoCard {
        Text(tr("Arterkennung einrichten", "Set up species recognition"), fontWeight = FontWeight.SemiBold)
        if (!packProgress()) {
            val rest = wanted?.let { p -> app.nature.missing(p).takeIf { it.isNotEmpty() && it.size < packs.files(p).size } }
            if (rest != null) {
                val bytes = rest.sumOf { it.bytes }
                Text(
                    tr("Es fehlt noch ein Teil (${formatBytes(bytes)}). Was schon auf dem Handy ist, wird nicht nochmals geladen.",
                        "One part is still missing (${formatBytes(bytes)}). What is already on your phone is not downloaded again."),
                    style = MaterialTheme.typography.bodySmall,
                )
                FilledTonalButton(onClick = { gate.request(bytes, spaceProblem(facts.free, bytes)) { app.nature.download(wanted!!, it) } }) { Text(tr("Herunterladen", "Download")) }
            } else {
                Text(
                    tr("Läuft komplett auf dem Handy, ohne Internet. Dafür wird einmalig ein Erkennungsmodell geladen.",
                        "Runs entirely on the phone, without internet. A recognition model is downloaded once."),
                    style = MaterialTheme.typography.bodySmall,
                )
                PackChoice(packs.available.map { it to packs.bytes(it) }, choice, facts.recommended.takeIf { packs.available.size > 1 }) { choice = it }
                FilledTonalButton(onClick = {
                    val need = packs.bytes(choice)
                    gate.request(need, spaceProblem(facts.free, need)) { app.nature.download(choice, it) }
                }) { Text(if (error != null) tr("Nochmals herunterladen", "Download again") else tr("Herunterladen", "Download")) }
            }
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

/** Zur anderen Erkennung wechseln; die bisherige bleibt, bis die neue vollständig und geprüft ist. */
@Composable
fun PackSwitch() {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val gate = rememberDownloadGate()
    val pack by app.nature.pack.collectAsState()
    val wanted by app.nature.wanted.collectAsState()
    val now = pack ?: return
    val other = app.nature.packs.available.firstOrNull { it != now } ?: return
    Column {
        Text(tr("Erkennung", "Recognition") + ": " + now.label, fontWeight = FontWeight.SemiBold)
        if (wanted != now && packProgress()) return@Column
        val need = app.nature.packs.bytes(other)
        Text(other.label + ": " + other.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = { gate.request(need, spaceProblem(Storage.freeBytes(ctx), need)) { app.nature.download(other, it) } }) {
            Text(tr("Zu ${other.label} wechseln", "Switch to ${other.label}") + " (${formatBytes(need)})")
        }
    }
}

/** Beispielfotos zum Vergleichen: freiwillig, getrennt von der Erkennung */
@Composable
fun PhotosCard() {
    val app = RucksageApp.instance
    val have by app.nature.photos.collectAsState()
    val downloads by app.downloads.active.collectAsState()
    val gate = rememberDownloadGate()
    val packs = app.nature.packs.photos
    if (packs.isEmpty()) return
    InfoCard {
        Text(tr("Beispielfotos", "Example photos"), fontWeight = FontWeight.SemiBold)
        Text(
            tr("Ein kleines Foto zu jeder vorgeschlagenen Art, zum Vergleichen ohne Internet.", "A small photo next to each suggested species, to compare without internet."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        packs.forEachIndexed { i, f ->
            val d = downloads.firstOrNull { it.fileName == f.name }
            val title = if (i == 0) tr("Häufige Arten", "Common species") else tr("Weitere Arten", "More species")
            when {
                f.name in have -> Text("✓ $title (${formatBytes(f.bytes)})", style = MaterialTheme.typography.bodyMedium)
                d != null -> DownloadRow(d) { app.downloads.cancel(d.id) }
                else -> OutlinedButton(onClick = { gate.request(f.bytes) { app.nature.downloadPhotos(f, it) } }) { Text("$title (${formatBytes(f.bytes)})") }
            }
        }
        if (have.isNotEmpty()) TextButton(onClick = { app.nature.deletePhotos() }) { Text(tr("Beispielfotos löschen", "Delete example photos")) }
    }
}

/** Einmal nach dem ersten Start */
object Setup {
    private const val KEY = "setup_v1"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun done(ctx: Context) = prefs(ctx).getBoolean(KEY, false)
    fun finish(ctx: Context) = prefs(ctx).edit().putBoolean(KEY, true).apply()
}

@Composable
fun SetupScreen(onDone: () -> Unit) {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val gate = rememberDownloadGate()
    val packs = app.nature.packs
    val facts = remember { DeviceFacts.of(ctx) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SetupContent(facts, packs.available.map { it to packs.bytes(it) }, packs.photos.firstOrNull()?.bytes ?: 0, onLater = onDone) { p, photos ->
                val need = packs.bytes(p) + if (photos) packs.photos.first().bytes else 0
                gate.request(need, spaceProblem(facts.free, need)) { allow ->
                    app.nature.download(p, allow)
                    if (photos) app.nature.downloadPhotos(packs.photos.first(), allow)
                    onDone()
                }
            }
        }
    }
}

@Composable
fun SetupContent(facts: DeviceFacts, options: List<Pair<Pack, Long>>, photoBytes: Long, onLater: () -> Unit, onDownload: (Pack, Boolean) -> Unit) {
    val offered = options.map { it.first }
    var choice by rememberSaveable { mutableStateOf(facts.recommended.takeIf { it in offered } ?: offered.first()) }
    var photos by rememberSaveable { mutableStateOf(photoBytes > 0) }
    Text(tr("Pflanzen und Pilze ohne Internet bestimmen", "Identify plants and fungi without internet"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Text(tr("Dafür lädst du einmal ein Erkennungsmodell. Alles andere in der App geht auch ohne.", "For this you download a recognition model once. Everything else in the app works without it."))
    Text(
        tr("Dein Handy: ${formatBytes(facts.ram)} Arbeitsspeicher, ${formatBytes(facts.free)} frei", "Your phone: ${formatBytes(facts.ram)} memory, ${formatBytes(facts.free)} free"),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    PackChoice(options, choice, facts.recommended.takeIf { offered.size > 1 }) { choice = it }
    if (photoBytes > 0) Row(Modifier.fillMaxWidth().toggleable(photos, role = Role.Checkbox) { photos = it }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(photos, onCheckedChange = null)
        Text(tr("Beispielfotos", "Example photos") + " (${formatBytes(photoBytes)})", Modifier.padding(start = 10.dp))
    }
    // beide Wege gleich gross: niemand muss etwas laden
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = onLater, modifier = Modifier.weight(1f)) { Text(tr("Jetzt nicht", "Not now")) }
        OutlinedButton(onClick = { onDownload(choice, photos) }, modifier = Modifier.weight(1f)) { Text(tr("Herunterladen", "Download")) }
    }
    Text(tr("Ändern kannst du das jederzeit im Bereich «Natur».", "You can change this at any time in the Nature section."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
