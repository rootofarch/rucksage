package app.rucksage.ui

import app.rucksage.core.tr

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.rucksage.RucksageApp
import app.rucksage.ai.ImagePrep
import app.rucksage.core.DownloadKind
import app.rucksage.core.Storage
import app.rucksage.core.formatBytes
import app.rucksage.nature.Identification
import app.rucksage.nature.NatureEngine
import app.rucksage.nature.PhotoQuality
import app.rucksage.PhotoSource
import androidx.compose.runtime.saveable.rememberSaveable
import app.rucksage.nature.Ranking
import app.rucksage.nature.SpeciesHit
import app.rucksage.wiki.RagSource
import java.io.File

@Composable
fun NatureScreen() {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val installed by app.nature.installed.collectAsState()
    val verifying by app.nature.verifying.collectAsState()
    val error by app.nature.error.collectAsState()
    val current by app.nature.current.collectAsState()
    val downloads by app.downloads.active.collectAsState()
    val download = downloads.firstOrNull { it.kind == DownloadKind.MODEL && it.fileName == NatureEngine.MODEL_FILE }
    val active = LocalTabActive.current
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val gate = rememberDownloadGate()
    var confirmDelete by remember { mutableStateOf(false) }

    BackHandler(enabled = active && current != null) { app.nature.clear() }
    LaunchedEffect(installed, active) { if (installed && active) app.nature.prewarm() }

    val pickLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) app.nature.identifyPhoto(uri)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) app.nature.identifyPhoto(u)
    }

    fun takePhoto() {
        val f = ImagePrep.cameraFile(ctx)
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        cameraUri = u
        try {
            cameraLauncher.launch(u)
        } catch (e: Exception) {
            Toast.makeText(ctx, tr("Keine Kamera-App gefunden", "No camera app found"), Toast.LENGTH_SHORT).show()
        }
    }

    // Weiteres Foto desselben Exemplars
    var moreUri by remember { mutableStateOf<Uri?>(null) }
    val moreCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = moreUri
        if (ok && u != null) app.nature.addPhoto(u)
    }
    val morePick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) app.nature.addPhoto(uri) }
    fun takeAnother() {
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", ImagePrep.cameraFile(ctx))
        moreUri = u
        runCatching { moreCamera.launch(u) }
    }

    // Auslöser auf der Startseite
    val wantPhoto by app.takePhoto.collectAsState()
    LaunchedEffect(wantPhoto) {
        val w = wantPhoto
        if (w != null) {
            app.takePhoto.value = null
            if (installed) {
                if (w == PhotoSource.CAMERA) takePhoto()
                else pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
    }

    fun requestDownload() {
        val free = Storage.freeBytes(ctx)
        val problems = if (free in 0 until NatureEngine.MODEL_BYTES + 200_000_000) listOf(
            tr("Nur noch ${formatBytes(free)} frei, das Erkennungsmodell braucht ${formatBytes(NatureEngine.MODEL_BYTES)}. Trotzdem versuchen?",
                "Only ${formatBytes(free)} free, the recognition model needs ${formatBytes(NatureEngine.MODEL_BYTES)}. Try anyway?"),
        ) else emptyList()
        gate.request(NatureEngine.MODEL_BYTES, problems) { app.nature.download(it) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(tr("Natur bestimmen", "Identify nature"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    tr("Pflanzen, Pilze und Tiere fotografieren und bestimmen – ohne Internet.", "Photograph and identify plants, fungi and animals – without internet."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (!installed) {
            item {
                InfoCard {
                    Text(tr("Arterkennung einrichten", "Set up species recognition"), fontWeight = FontWeight.SemiBold)
                    Text(
                        tr(
                            "Erkennt rund 90 000 Pflanzen, Pilze, Vögel, Insekten und andere Tiere aus aller Welt. " +
                                "Die Erkennung läuft komplett auf dem Handy. Dafür wird einmalig ein Erkennungsmodell " +
                                "geladen (${formatBytes(NatureEngine.MODEL_BYTES)}).",
                            "Recognises about 90,000 plants, fungi, birds, insects and other animals from around the world. " +
                                "Recognition runs entirely on the phone. A recognition model is downloaded once " +
                                "(${formatBytes(NatureEngine.MODEL_BYTES)}).",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    when {
                        verifying -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(tr("Download wird geprüft …", "Checking download …"), style = MaterialTheme.typography.bodySmall)
                        }
                        download != null -> {
                            DownloadRow(download, canRetry = false) { app.downloads.cancel(download.id) }
                            if (download.failed) {
                                FilledTonalButton(onClick = {
                                    gate.request(NatureEngine.MODEL_BYTES) { app.nature.retryOtherSource(download.id, it) }
                                }) { Text(tr("Andere Quelle versuchen", "Try another source")) }
                            }
                        }
                        else -> FilledTonalButton(onClick = { requestDownload() }) {
                            Text(if (error != null) tr("Nochmals herunterladen", "Download again") else tr("Herunterladen", "Download"))
                        }
                    }
                    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { takePhoto() }, modifier = Modifier.weight(1f)) { Text(tr("Foto aufnehmen", "Take photo")) }
                    OutlinedButton(onClick = {
                        pickLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.weight(1f)) { Text(tr("Aus der Galerie", "From gallery")) }
                }
            }
            error?.let { e ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton(onClick = { app.nature.clearError() }) { Text("OK") }
                    }
                }
            }
            val id = current
            if (id == null) {
                item {
                    InfoCard {
                        Text(tr("Tipps für gute Ergebnisse", "Tips for good results"), fontWeight = FontWeight.SemiBold)
                        Text(
                            tr(
                                "• Das Lebewesen gross und scharf in die Bildmitte nehmen – ausgewertet wird der quadratische Ausschnitt in der Mitte.\n" +
                                    "• Pflanzen: Blüte oder Blätter von nahem. Pilze: von der Seite, mit Stiel und Hutunterseite.\n" +
                                    "• Bei Unsicherheit mehrere Fotos aus verschiedenen Blickwinkeln machen.",
                                "• Fill the frame with the organism and keep it sharp – the square area in the centre is analysed.\n" +
                                    "• Plants: flower or leaves up close. Mushrooms: from the side, with stem and underside of the cap.\n" +
                                    "• If unsure, take several photos from different angles.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            } else {
                resultItems(id, onAnother = { takeAnother() }, onAnotherFromGallery = {
                    morePick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
            }
        }

        item { AtlasCard() }

        item {
            Text(
                tr(
                    "So funktioniert es: Das Bildmodell BioCLIP 2 (Imageomics Institute, MIT-Lizenz) vergleicht das Foto mit " +
                        "rund 90 000 Arten aus aller Welt (iNaturalist); häufige Arten und Arten aus dem Land des Fotos werden bevorzugt. " +
                        "Die Erkennung liegt oft richtig, ersetzt aber keine Bestimmung durch Fachleute.",
                    "How it works: the image model BioCLIP 2 (Imageomics Institute, MIT license) compares the photo with " +
                        "about 90,000 species from around the world (iNaturalist); common species and species from the photo's country are preferred. " +
                        "It is often right, but it does not replace identification by an expert.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (installed) {
                TextButton(onClick = { confirmDelete = true }) { Text(tr("Erkennungsmodell löschen", "Delete recognition model") + " (${formatBytes(NatureEngine.MODEL_BYTES)})") }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("Erkennungsmodell löschen?", "Delete recognition model?")) },
            text = { Text(tr("Die Arterkennung funktioniert danach erst wieder, wenn du das Modell neu herunterlädst.", "Species recognition will only work again after you download the model again.")) },
            confirmButton = {
                TextButton(onClick = {
                    app.nature.delete()
                    confirmDelete = false
                }) { Text(tr("Löschen", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Abbrechen", "Cancel")) } },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.resultItems(id: Identification, onAnother: () -> Unit, onAnotherFromGallery: () -> Unit) {
    item {
        val thumb = remember(id.photo) { ImagePrep.thumbnail(id.photo.absolutePath, 900)?.asImageBitmap() }
        if (thumb != null) {
            Image(
                thumb,
                contentDescription = tr("Foto", "Photo"),
                modifier = Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(20.dp)),
                contentScale = ContentScale.Crop,
            )
        }
    }
    if (id.busy) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(tr("Wird bestimmt …", "Identifying …"))
            }
        }
    }
    id.error?.let { e ->
        item { Text(e, color = MaterialTheme.colorScheme.error) }
    }
    val r = id.ranking ?: return
    val shown = r.hits.filterIndexed { i, h -> i == 0 || h.probability >= 0.01f }
    val name = { h: SpeciesHit -> nameOf(h, id.articles[h.species.scientific]) }

    item { ResultHeader(r, id.more.size + 1, name) }
    id.quality?.let { q -> item { QualityHint(q) } }
    item { DangerBanner(r, name) }
    if (!id.busy) item {
        var open by rememberSaveable(id.photo.name) { mutableStateOf(false) }
        val files = listOf(id.photo) + id.more
        val thumbs = remember(files) { files.map { ImagePrep.thumbnail(it.absolutePath, 300)?.asImageBitmap() } }
        MorePhotos(r.top?.species, thumbs, open, onToggle = { open = !open }, onCamera = onAnother, onGallery = onAnotherFromGallery)
    }
    item {
        Column {
            Text(
                if (r.level == Ranking.Level.UNKNOWN) tr("Nur Möglichkeiten, kein Ergebnis", "Only possibilities, not a result") else tr("Vergleiche selbst", "Compare for yourself"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            r.region?.let { reg ->
                Text(
                    tr("Arten aus $reg werden bevorzugt (Ort des Fotos oder Standort).", "Species from $reg are preferred (photo location or your location)."),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    val sure = r.level == Ranking.Level.SURE && r.risks.isEmpty()
    itemsIndexed(shown, key = { _, h -> h.species.scientific }) { i, h -> HitCard(h, id.articles[h.species.scientific], showEdibility = sure && i == 0) }
    if (!r.unclear) r.top?.species?.takeIf { it.edibleRisk }?.let { s -> item { Lookalikes(s) } }

    if (shown.any { it.species.edibleRisk }) {
        item {
            Text(
                tr(
                    "Nie etwas essen oder als Heilmittel verwenden, nur weil die App es erkannt hat. Fotos zeigen nicht alle " +
                        "Merkmale, und viele essbare Arten haben giftige Doppelgänger. Pilze immer von einer Pilzkontrolle oder Pilzberatung prüfen lassen.",
                    "Never eat anything or use it as a remedy just because the app recognised it. Photos do not show every " +
                        "feature, and many edible species have poisonous look-alikes. Always have mushrooms checked by a mushroom expert.",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    item { AskAiButton(id) }
}

/** Hinweis bei schlechtem Foto – das Ergebnis wird trotzdem gezeigt */
@Composable
private fun QualityHint(q: PhotoQuality) {
    InfoCard {
        Text(
            when (q) {
                PhotoQuality.BLURRY -> tr("Das Foto ist unscharf", "The photo is blurry")
                PhotoQuality.DARK -> tr("Das Foto ist sehr dunkel", "The photo is very dark")
            },
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            tr("Das Ergebnis ist deshalb unsicherer. Ein scharfes Foto bei Tageslicht hilft.", "The result is less certain because of this. A sharp photo in daylight helps."),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun nameOf(h: SpeciesHit, article: RagSource?): String {
    val s = h.species
    if (s.hasCommonName) return s.displayName
    if (article != null && !article.title.equals(s.scientific, ignoreCase = true)) return article.title
    return s.scientific
}

/** «91 %», auf Türkisch «%91» */
internal fun percent(p: Float): String {
    val n = if (p < 0.01f) "< 1" else "${(p * 100).toInt()}"
    return if (app.rucksage.core.Lang.current == app.rucksage.core.Language.TR) "%$n".replace("%< ", "< %") else "$n %"
}

@Composable
internal fun HitCard(h: SpeciesHit, article: RagSource?, showEdibility: Boolean) {
    val s = h.species
    InfoCard {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SpeciesThumb(s)
            Column(Modifier.weight(1f)) {
                Text(nameOf(h, article), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(s.scientific) }
                        append(" · ")
                        append(s.groupLabel)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(percent(h.probability), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
        ProgressBar({ h.probability }, Modifier.fillMaxWidth())
        if (s.danger.isNotBlank()) {
            Text("⚠ ${s.dangerText}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
        }
        // Essbarkeit nur, wenn das Ergebnis sicher ist und kein Vorschlag gefährlich ist
        if (showEdibility) EdibilityNote(s)
        AllergyNotes(s)
        var detail by remember { mutableStateOf(false) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { detail = true }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(tr("Mehr zur Art", "More about it"))
            }
            if (article != null && article.url.isNotBlank()) {
                TextButton(onClick = { RucksageApp.instance.pendingArticle.value = article.url }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(tr("Nachlesen", "Read more"))
                }
            }
        }
        if (detail) SpeciesDetailDialog(s, onClose = { detail = false })
    }
}

/** «Was lebt wo?»: Artenliste eines Landes, ohne Foto und ohne Erkennungsmodell */
@Composable
private fun AtlasCard() {
    val app = RucksageApp.instance
    var region by remember { mutableStateOf<app.rucksage.maps.RegionDef?>(null) }
    var picker by remember { mutableStateOf(false) }
    InfoCard {
        Text(tr("Was lebt wo?", "What lives where?"), fontWeight = FontWeight.SemiBold)
        Text(
            tr(
                "Pflanzen, Pilze und Tiere eines Landes, häufigste zuerst – mit giftigen und gefährlichen Arten, Verbreitung auf der Karte, Artikel und KI.",
                "Plants, fungi and animals of a country, most common first – with poisonous and dangerous species, distribution on the map, articles and AI.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val home = remember {
                val iso = java.util.Locale.getDefault().country
                app.mapLibrary.regions.firstOrNull { it.iso.equals(iso, ignoreCase = true) }
                    ?: app.mapLibrary.regions.firstOrNull { it.iso == "CH" }
            }
            if (home != null) FilledTonalButton(onClick = { region = home }) { Text(home.displayName) }
            OutlinedButton(onClick = { picker = true }) { Text(tr("Anderes Land", "Other country")) }
        }
    }
    region?.let { r -> SpeciesListDialog(r) { region = null } }
    if (picker) CountryPicker(tr("Land wählen", "Choose country"), onPick = { region = it; picker = false }, onDismiss = { picker = false })
}

@Composable
private fun AskAiButton(id: Identification) {
    val app = RucksageApp.instance
    val ctx = LocalContext.current
    val ready by app.ai.ready.collectAsState()
    val busy by app.ai.busy.collectAsState()
    OutlinedButton(
        enabled = !busy,
        onClick = {
            if (ready) {
                // Foto in den Chat übernehmen (der Natur-Ordner wird beim nächsten Foto geleert)
                val copy = File(ImagePrep.chatDir(ctx), "natur_${System.currentTimeMillis()}.jpg")
                runCatching { id.photo.copyTo(copy, overwrite = true) }
                val question = if (id.ranking?.unclear == true) tr("Was ist auf diesem Foto zu sehen?", "What can be seen in this photo?")
                else tr("Was ist das für eine Art? Woran erkenne ich sie, und womit kann man sie verwechseln?", "What species is this? How do I recognise it, and what can it be confused with?")
                app.ai.send(question, if (copy.exists()) copy else null, id.ranking)
            }
            app.openTab.value = "AI"
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (ready) tr("Die KI dazu fragen", "Ask the AI about it") else tr("KI-Assistent einrichten", "Set up AI assistant"))
    }
}
