package app.rucksage.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.rucksage.RucksageApp
import app.rucksage.ai.OnlineAi
import app.rucksage.core.AppSettings
import app.rucksage.core.tr

@Composable
private fun Points(vararg texts: String) = texts.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }

/** Zustimmung zur Online-KI: sagt genau, was das Handy verlässt, bevor etwas eingeschaltet wird. */
@Composable
fun OnlineAiDialog(onClose: () -> Unit) {
    val online = RucksageApp.instance.ai.online
    val ctx = LocalContext.current
    var key by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Online-KI einschalten?", "Turn on online AI?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Damit ist der KI-Chat nicht mehr offline.", "This means the AI chat is no longer offline."), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                Points(
                    tr("An Google (Gemini) gesendet werden: deine Fragen, der bisherige Chat, angehängte Fotos und passende Auszüge aus der App.",
                        "Sent to Google (Gemini): your questions, the chat so far, attached photos and matching excerpts from the app."),
                    tr("Im kostenlosen Tarif kann Google diese Inhalte zur Verbesserung seiner Produkte nutzen, und Menschen können sie lesen. Sende nichts Privates.",
                        "On the free tier, Google may use this content to improve its products, and people may read it. Do not send anything private."),
                    tr("Braucht Internet und mobile Daten. Ohne Verbindung antwortet das Modell auf dem Handy, falls eines gestartet ist.",
                        "It needs internet and uses mobile data. Without a connection, the model on your phone answers, if one is running."),
                    tr("Arterkennung, Handbuch und alles andere bleiben offline. Du kannst die Online-KI jederzeit ausschalten.",
                        "Species recognition, the handbook and everything else stay offline. You can turn online AI off at any time."),
                )
                Text(tr("Du brauchst einen eigenen, kostenlosen Schlüssel von Google AI Studio. Er wird verschlüsselt und nur auf diesem Handy gespeichert.",
                    "You need your own free key from Google AI Studio. It is stored encrypted and only on this phone."), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OnlineAi.KEY_URL))) } }) {
                    Text(tr("Schlüssel holen", "Get a key"))
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; failed = false },
                    singleLine = true,
                    label = { Text(if (online.hasKey) tr("Gespeicherter Schlüssel wird benutzt", "Using the saved key") else tr("Schlüssel einfügen", "Paste the key")) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = failed,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = key.isNotBlank() || online.hasKey, onClick = { if (online.enable(key)) onClose() else failed = true }) {
                Text(tr("Online-KI einschalten", "Turn on online AI"))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Offline bleiben", "Stay offline")) } },
    )
}

/** Zustimmung zur Online-Karte */
@Composable
fun OnlineMapDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Online-Karte einschalten?", "Turn on the online map?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("Damit ist die Karte nicht mehr offline.", "This means the map is no longer offline."), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                Points(
                    tr("Die Kartenausschnitte, die du ansiehst, kommen von OpenFreeMap. Der Dienst sieht dabei deine IP-Adresse und welche Gegend du ansiehst.",
                        "The map areas you look at are loaded from OpenFreeMap. The service sees your IP address and which area you view."),
                    tr("Dein GPS-Standort wird nicht gesendet. Zentrierst du die Karte darauf, ist die Gegend aber erkennbar.",
                        "Your GPS position is not sent. If you centre the map on it, the area can still be recognised."),
                    tr("Braucht mobile Daten, solange du die Karte bewegst.", "It uses mobile data while you move the map."),
                    tr("Ohne Internet zeigt die App wieder deine heruntergeladenen Karten. Lade sie vor einer Reise trotzdem herunter.",
                        "Without internet, the app shows your downloaded maps again. Still download them before a trip."),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AppSettings.selectOnlineMap(true)
                onClose()
            }) { Text(tr("Online-Karte einschalten", "Turn on the online map")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Offline bleiben", "Stay offline")) } },
    )
}
