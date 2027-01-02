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
        title = { Text(tr("Turn on online AI?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("This means the AI chat is no longer offline."), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                Points(
                    tr(
                        "Sent to Google (Gemini): your questions, the chat so far, attached photos and matching excerpts from the app."),
                    tr(
                        "On the free tier, Google may use this content to improve its products, and people may read it. Do not send anything private."),
                    tr(
                        "It needs internet and uses mobile data. Without a connection, the model on your phone answers, if one is running."),
                    tr(
                        "Species recognition, the handbook and everything else stay offline. You can turn online AI off at any time."),
                )
                Text(tr(
                    "You need your own free key from Google AI Studio. It is stored encrypted and only on this phone."), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(OnlineAi.KEY_URL))) } }) {
                    Text(tr("Get a key"))
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it; failed = false },
                    singleLine = true,
                    label = { Text(if (online.hasKey) tr("Using the saved key") else tr("Paste the key")) },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = failed,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = key.isNotBlank() || online.hasKey, onClick = { if (online.enable(key)) onClose() else failed = true }) {
                Text(tr("Turn on online AI"))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Stay offline")) } },
    )
}

/** Zustimmung zur Online-Karte */
@Composable
fun OnlineMapDialog(onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("Turn on the online map?")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("This means the map is no longer offline."), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                Points(
                    tr(
                        "The map areas you look at are loaded from OpenFreeMap. The service sees your IP address and which area you view."),
                    tr(
                        "Your GPS position is not sent. If you centre the map on it, the area can still be recognised."),
                    tr("It uses mobile data while you move the map."),
                    tr(
                        "Without internet, the app shows your downloaded maps again. Still download them before a trip."),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AppSettings.selectOnlineMap(true)
                onClose()
            }) { Text(tr("Turn on the online map")) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("Stay offline")) } },
    )
}
