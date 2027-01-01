package app.rucksage.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.rucksage.RucksageApp
import app.rucksage.core.tr
import app.rucksage.nature.Distinguish
import app.rucksage.nature.Species
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Für Tests austauschbar */
val LocalSpeciesExtras = androidx.compose.runtime.staticCompositionLocalOf<app.rucksage.nature.SpeciesExtras?> { null }

@Composable
private fun extras() = LocalSpeciesExtras.current ?: RucksageApp.instanceOrNull?.speciesExtras

@Composable
private fun photoOf(s: Species): ImageBitmap? {
    val ex = extras()
    val bmp by produceState<ImageBitmap?>(null, s.index) {
        value = withContext(Dispatchers.IO) { ex?.photo(s)?.asImageBitmap() }
    }
    return bmp
}

/** Kleines Beispielfoto zum Vergleichen; antippen zeigt es gross mit Urheber. Ohne Foto wird nichts gezeigt. */
@Composable
fun SpeciesThumb(s: Species, size: Dp = 76.dp) {
    var large by remember { mutableStateOf(false) }
    val bmp = photoOf(s) ?: return
    Image(
        bmp,
        contentDescription = tr("Beispielfoto", "Example photo") + ": " + s.displayName,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp)).clickable { large = true },
    )
    if (large) AlertDialog(
        onDismissRequest = { large = false },
        title = { Text(s.displayName) },
        text = { SpeciesPhoto(s) },
        confirmButton = { TextButton(onClick = { large = false }) { Text(tr("Schliessen", "Close")) } },
    )
}

/** Grosses Beispielfoto mit Urheber und Lizenz */
@Composable
fun SpeciesPhoto(s: Species) {
    val bmp = photoOf(s) ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(
            bmp,
            contentDescription = tr("Beispielfoto", "Example photo") + ": " + s.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(12.dp)),
        )
        Text(
            tr("Beispielfoto", "Example photo") + " · " + extras()?.credit(s).orEmpty() + " · iNaturalist",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Hinweise zu Allergie und Haut. Quellen: WHO/IUIS Allergen Nomenclature, DermNet, CAES. */
@Composable
fun AllergyNotes(s: Species) {
    s.allergyTexts.forEach {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
    }
}

/** Was Nachschlagewerke zur Essbarkeit sagen – immer mit der Einschränkung, nie als Urteil über das Foto. */
@Composable
fun EdibilityNote(s: Species) {
    if (!s.edibleRisk || s.danger.isNotBlank()) return
    Text(
        if (s.inedible) tr("Gilt als ungeniessbar oder riskant. Nicht essen.", "Listed as inedible or risky. Do not eat it.")
        else if (s.edible) tr(
            "Steht in Nachschlagewerken als essbar. Das gilt für die Art, nicht für das, was vor dir steht: nie aufgrund eines Fotos essen.",
            "Listed as edible in reference works. This is about the species, not about what is in front of you: never eat it because of a photo.",
        ) else tr(
            "Keine Angabe, ob die Art essbar ist. Das heisst nicht, dass sie ungefährlich ist.",
            "No information on whether it is edible. That does not mean it is safe.",
        ),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Gefährliche Doppelgänger mit Foto, Warnung und – wo geprüft – Unterscheidungsmerkmalen */
@Composable
fun Lookalikes(s: Species) {
    val ex = extras()
    val list by produceState(emptyList<Species>(), s.index) {
        value = withContext(Dispatchers.Default) { ex?.lookalikes(s).orEmpty() }
    }
    if (list.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            tr("Giftige oder gefährliche Doppelgänger", "Poisonous or dangerous look-alikes"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.error,
        )
        list.forEach { l ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                SpeciesThumb(l, 64.dp)
                Column(Modifier.weight(1f)) {
                    Text(l.displayName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    Text(l.scientific, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("⚠ " + l.dangerText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Distinguish.text(s.scientific, l.scientific)?.let {
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                }
            }
        }
        Text(
            tr("Diese Arten werden oft verwechselt. Die Liste ist nicht vollständig.", "These species are often confused. The list is not complete."),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
