package app.rucksage.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.rucksage.core.tr
import app.rucksage.nature.Species

/** Alles, was die Startseite zeigt – ohne Zugriff auf die App, damit man sie in Tests zeichnen kann. */
class HomeState(
    val recognition: Boolean,
    val maps: Int,
    val aiReady: Boolean,
    val aiText: String,
    val lastPhoto: ImageBitmap? = null,
    val lastTitle: String = "",
    val lastNote: String = "",
    val lastSeverity: Species.Severity = Species.Severity.NONE,
    /** Number of saved finds */
    val finds: Int = 0,
)

class HomeActions(
    val settings: () -> Unit = {},
    val photo: () -> Unit = {},
    val gallery: () -> Unit = {},
    val map: () -> Unit = {},
    val species: () -> Unit = {},
    val handbook: () -> Unit = {},
    val ai: () -> Unit = {},
    val last: () -> Unit = {},
    val finds: () -> Unit = {},
)

@Composable
fun HomeContent(s: HomeState, a: HomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandTitle(Modifier.weight(1f))
            IconButton(onClick = a.settings) { Icon(Icons.Filled.Settings, contentDescription = tr("Einstellungen", "Settings")) }
        }

        // Der Kern der App: fotografieren und wissen, was es ist
        Column(
            Modifier.fillMaxWidth().background(HeroGreen, RoundedCornerShape(26.dp)).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(tr("Was hast du gefunden?", "What did you find?"), style = MaterialTheme.typography.headlineMedium, color = HeroButton)
            Text(
                tr("Pflanze, Pilz oder Tier. Funktioniert ohne Internet.", "Plant, mushroom or animal. Works without internet."),
                style = MaterialTheme.typography.bodyMedium,
                color = HeroButton.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = a.photo,
                colors = ButtonDefaults.buttonColors(containerColor = HeroButton, contentColor = HeroOnButton),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Icon(CameraIcon, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (s.recognition) tr("Foto aufnehmen", "Take photo") else tr("Arterkennung einrichten", "Set up species recognition"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (s.recognition) TextButton(onClick = a.gallery, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(tr("Aus der Galerie", "From gallery"), color = HeroButton, fontWeight = FontWeight.SemiBold)
            } else Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val t = Modifier.weight(1f).fillMaxHeight()
            Tile(MapIcon, tr("Karte", "Map"), if (s.maps > 0) tr("${s.maps} geladen", "${s.maps} loaded") else tr("Noch leer", "Still empty"), a.map, t)
            Tile(LeafIcon, tr("Arten", "Species"), tr("Was lebt hier?", "What lives here?"), a.species, t)
            Tile(BookIcon, tr("Handbuch", "Handbook"), tr("Notfälle", "Emergencies"), a.handbook, t)
        }

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = a.ai).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(ChatIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("KI-Assistent", "AI assistant"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(s.aiText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(
                onClick = a.ai,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) { Text(if (s.aiReady) tr("Öffnen", "Open") else tr("Einrichten", "Set up")) }
        }

        if (s.finds > 0) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = a.finds).padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Text(tr("Meine Funde", "My finds"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${s.finds}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }

        if (s.lastPhoto != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Letzte Bestimmung", "Last identification"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = a.last),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(s.lastPhoto, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(60.dp).clip(RoundedCornerShape(14.dp)))
                Column {
                    Text(s.lastTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        s.lastNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (s.lastSeverity == Species.Severity.NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, text: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        // lange Wörter wie «Справочник» verkleinern statt mitten im Wort umbrechen
        val style = MaterialTheme.typography.titleMedium
        BasicText(
            title,
            style = style.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
