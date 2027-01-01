package app.rucksage.ui

import app.rucksage.core.tr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.rucksage.core.DownloadInfo
import androidx.compose.ui.res.painterResource
import app.rucksage.R
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon

/** Logo (backpack) with the app name */
@Composable
fun BrandTitle(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_mark), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(10.dp))
        Text("Rucksage", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

@Composable
fun DownloadRow(d: DownloadInfo, canRetry: Boolean = true, onCancel: () -> Unit) {
    val downloads = app.rucksage.RucksageApp.instance.downloads
    val gate = rememberDownloadGate()
    val left = (d.total - d.downloaded).coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    d.statusText(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (d.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (d.waitsForWifi) TextButton(onClick = { downloads.retry(d.id, allowMetered = true) }) { Text(tr("Mobile Daten nutzen", "Use mobile data")) }
            if (d.failed && canRetry && d.id < 0) TextButton(onClick = { gate.request(left) { allow -> downloads.retry(d.id, allow) } }) { Text(tr("Erneut", "Retry")) }
            TextButton(onClick = onCancel) { Text(if (d.failed) tr("Entfernen", "Remove") else tr("Abbrechen", "Cancel")) }
        }
        if (!d.failed) {
            if (d.total > 0) ProgressBar({ d.progress }, Modifier.fillMaxWidth())
            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Fortschrittsbalken ohne den Punkt am Ende und ohne Lücke (Material 3 zeichnet sonst beides) */
@androidx.compose.runtime.Composable
fun ProgressBar(progress: () -> Float, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    androidx.compose.material3.LinearProgressIndicator(
        progress = progress,
        modifier = modifier,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}
