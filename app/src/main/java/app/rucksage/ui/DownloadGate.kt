package app.rucksage.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.rucksage.core.NetState
import app.rucksage.core.formatBytes
import app.rucksage.core.tr

/**
 * Einzige Stelle, die vor einem Download nachfragt: alle Einwände (Speicher, Arbeitsspeicher, mobile Daten)
 * stehen zusammen in einem Fenster.
 */
class DownloadGate internal constructor(private val net: () -> NetState) {
    internal class Ask(val bytes: Long, val problems: List<String>, val metered: Boolean, val start: (Boolean) -> Unit)

    internal var ask by mutableStateOf<Ask?>(null)

    /**
     * [bytes]: Grösse, 0 oder kleiner = unbekannt. [start] bekommt, ob mobile Daten erlaubt sind;
     * ohne Erlaubnis wartet der Download auf WLAN.
     */
    fun request(bytes: Long, problems: List<String> = emptyList(), start: (allowMetered: Boolean) -> Unit) {
        val small = bytes in 1 until NetState.ASK_ABOVE_BYTES
        val metered = !small && net().metered
        if (metered || problems.isNotEmpty()) ask = Ask(bytes, problems, metered, start) else start(small)
    }
}

@Composable
fun rememberDownloadGate(): DownloadGate {
    val ctx = LocalContext.current.applicationContext
    val gate = remember { DownloadGate { NetState.now(ctx) } }
    gate.ask?.let { a ->
        fun close(allow: Boolean?) {
            gate.ask = null
            if (allow != null) a.start(allow)
        }
        AlertDialog(
            onDismissRequest = { close(null) },
            title = { Text(tr("Herunterladen?", "Download?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    a.problems.forEach { Text(it) }
                    if (a.metered) {
                        Text(
                            if (a.bytes > 0) tr("Du nutzt mobile Daten oder eine Verbindung mit Datenlimit. Der Download ist etwa ${formatBytes(a.bytes)} gross.",
                                "You are on mobile data or a metered connection. The download is about ${formatBytes(a.bytes)}.")
                            else tr("Du nutzt mobile Daten oder eine Verbindung mit Datenlimit. Die Grösse ist vorher nicht bekannt.",
                                "You are on mobile data or a metered connection. The size is not known in advance."),
                        )
                        Text(tr("Wartende Downloads laufen im WLAN weiter. Falls nicht, öffne kurz die App.",
                            "Waiting downloads continue on Wi-Fi. If they do not, open the app briefly."))
                    }
                }
            },
            confirmButton = {
                if (a.metered) {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { close(false) }) { Text(tr("Auf WLAN warten", "Wait for Wi-Fi")) }
                        TextButton(onClick = { close(true) }) { Text(tr("Mobile Daten nutzen", "Use mobile data")) }
                        TextButton(onClick = { close(null) }) { Text(tr("Abbrechen", "Cancel")) }
                    }
                } else {
                    TextButton(onClick = { close(false) }) { Text(tr("Ja, starten", "Yes, start")) }
                }
            },
            dismissButton = if (a.metered) null else {
                { TextButton(onClick = { close(null) }) { Text(tr("Abbrechen", "Cancel")) } }
            },
        )
    }
    return gate
}
