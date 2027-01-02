package app.rucksage.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.rucksage.core.tr
import app.rucksage.nature.NatureEngine
import app.rucksage.nature.Ranking
import app.rucksage.nature.Species
import app.rucksage.nature.SpeciesHit

private fun photosText(n: Int) = if (n == 1) tr("1 Foto", "1 photo") else tr("$n Fotos", "$n photos")

/** Kopf des Ergebnisses: sicher und wahrscheinlich nennen die Art, «Ich weiss es nicht» höchstens die Gattung. */
@Composable
fun ResultHeader(r: Ranking, photos: Int, name: (SpeciesHit) -> String) {
    val top = r.top
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (r.level == Ranking.Level.UNKNOWN || top == null) {
            Text(tr("Ich weiss es nicht", "I do not know"), style = MaterialTheme.typography.headlineLarge)
            Text(
                if (r.noLife && r.plantsOnly) tr(
                    "Das sieht nicht nach einer Pflanze oder einem Pilz aus, oder es ist zu klein im Bild. Lite kennt keine Tiere; dafür brauchst du die Erkennung «Voll».",
                    "This does not look like a plant or fungus, or it is too small in the photo. Lite does not know animals; for those you need the Full recognition.",
                ) else if (r.noLife) tr(
                    "Ich sehe kein Lebewesen deutlich. Geh näher heran und fotografiere Pflanze, Pilz oder Tier bildfüllend.",
                    "I cannot clearly see a living thing. Move closer so that the plant, mushroom or animal fills the photo.",
                ) else if (r.genus.isNotEmpty() && r.genusProbability >= Ranking.GENUS_FROM) tr(
                    "Das Foto passt zu mehreren Arten. Es sieht nach der Gattung ${r.genus} aus, genauer geht es nicht.",
                    "The photo fits several species. It looks like the genus ${r.genus}, but that is as far as I can go.",
                ) else tr(
                    "Das Foto passt zu mehreren Arten.",
                    "The photo fits several species.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                r.verdict + " · " + percent(top.probability) + " · " + photosText(photos),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(name(top), style = MaterialTheme.typography.headlineLarge)
            if (top.species.hasCommonName) Text(
                top.species.scientific,
                style = MaterialTheme.typography.bodyMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Warnung in zwei Stufen: dunkelrot für lebensgefährliche Arten, hell für andere. Betrifft sie nicht den ersten
 * Vorschlag, steht das dabei. Erscheint auch bei unklarem Ergebnis.
 */
@Composable
fun DangerBanner(r: Ranking, name: (SpeciesHit) -> String) {
    if (r.risks.isEmpty()) return
    val deadly = r.severity == Species.Severity.DEADLY
    val named = r.level != Ranking.Level.UNKNOWN
    val topHit = r.risks.firstOrNull { it.species.index == r.top?.species?.index }?.takeIf { named && it.species.severity == r.severity }
    val plant = r.risks.any { it.species.edibleRisk }
    val (bg, fg) = if (deadly) DeadlyRed to Color.White else MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(WarnIcon, contentDescription = tr("Warnung", "Warning"), tint = fg, modifier = Modifier.size(28.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                when {
                    topHit != null && deadly -> tr("Lebensgefährlich", "Life-threatening")
                    topHit != null -> if (plant) tr("Giftig oder schädlich", "Poisonous or harmful") else tr("Gefährlich", "Dangerous")
                    deadly -> tr("Wie eine tödliche Art behandeln", "Treat it as deadly")
                    else -> tr("Kann eine gefährliche Art sein", "It could be a dangerous species")
                },
                style = MaterialTheme.typography.titleLarge,
                color = fg,
            )
            r.risks.sortedByDescending { it.species.severity }.take(4).forEach {
                Text("${name(it)}: ${it.species.dangerText}", style = MaterialTheme.typography.bodyMedium, color = fg)
            }
            if (plant) Text(
                tr("Nichts davon essen. Hat jemand davon gegessen: Notruf oder Giftnotruf anrufen.", "Do not eat any part of it. If someone has, call emergency services or poison control."),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = fg,
            )
        }
    }
}

/** Ansichten, die bei dieser Gruppe am meisten helfen. Die erste ist das schon gemachte Foto. */
fun viewsFor(s: Species?): List<String> = when {
    s?.group == "Pilz" -> listOf(tr("Erstes Foto", "First photo"), tr("Hutunterseite", "Underside of the cap"), tr("Ganzer Stiel", "Whole stem"), tr("Stielgrund", "Base of the stem"))
    s == null || s.group == "Pflanze" -> listOf(tr("Erstes Foto", "First photo"), tr("Blatt von nahem", "Leaf from close up"), tr("Blüte oder Frucht", "Flower or fruit"), tr("Ganze Pflanze", "Whole plant"))
    else -> listOf(tr("Erstes Foto", "First photo"), tr("Von der Seite", "From the side"), tr("Von oben", "From above"), tr("Kopf von nahem", "Head from close up"))
}

/**
 * Freiwillig: weitere Ansichten desselben Exemplars. Ein Foto reicht immer für ein Ergebnis; zugeklappt ist es nur eine Zeile.
 */
@Composable
fun MorePhotos(s: Species?, photos: List<ImageBitmap?>, open: Boolean, onToggle: () -> Unit, onCamera: () -> Unit, onGallery: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Noch sicherer? (freiwillig)", "Want to be more certain? (optional)"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    if (s?.group == "Pilz") tr("Bei Pilzen helfen Unterseite und Stielgrund am meisten.", "For mushrooms, the underside and the base of the stem help most.")
                    else tr("Ein Foto reicht. Weitere Ansichten machen das Ergebnis zuverlässiger.", "One photo is enough. More views make the result more reliable."),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = onToggle) { Text(if (open) tr("Zuklappen", "Collapse") else tr("Fotos hinzufügen", "Add photos")) }
        }
        if (open) {
            val views = viewsFor(s)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until NatureEngine.MAX_PHOTOS) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val shape = RoundedCornerShape(12.dp)
                    val bmp = photos.getOrNull(i)
                    when {
                        bmp != null -> Image(bmp, contentDescription = views[i], contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).border(2.dp, MaterialTheme.colorScheme.primary, shape))
                        i == photos.size -> Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).border(2.dp, MaterialTheme.colorScheme.primary, shape).clickable(onClick = onCamera),
                            contentAlignment = Alignment.Center,
                        ) { Icon(CameraIcon, contentDescription = tr("Foto aufnehmen", "Take photo"), tint = MaterialTheme.colorScheme.primary) }
                        else -> Box(Modifier.fillMaxWidth().aspectRatio(1f).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape))
                    }
                    Text(views[i], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (s?.group == "Pilz") Text(
                tr("Manche tödlichen Arten erkennt man an der Knolle am Stielgrund. Vorsichtig ausgraben und danach die Hände waschen.",
                    "Some deadly species are recognised by the bulb at the base. Dig carefully and wash your hands afterwards."),
                style = MaterialTheme.typography.bodySmall,
            )
            if (photos.size < NatureEngine.MAX_PHOTOS) Row {
                OutlinedButton(onClick = onCamera) { Text(tr("Foto aufnehmen", "Take photo")) }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onGallery) { Text(tr("Aus der Galerie", "From gallery")) }
            }
        }
    }
}
