package app.rucksage.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import app.rucksage.core.NetState
import app.rucksage.core.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Freiwillige Online-KI (Google Gemini) mit dem eigenen Schlüssel der Person. Standardmässig aus.
 * Nur der Chat geht dann ins Internet, und nur nach ausdrücklicher Zustimmung ([app.rucksage.ui.OnlineAiDialog]).
 */
class OnlineAi(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("online-ai", Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean("on", false) && prefs.contains("key"))
    val enabled = _enabled.asStateFlow()

    val hasKey: Boolean get() = prefs.contains("key")

    /** Eingeschaltet und gerade erreichbar */
    fun usable(): Boolean = _enabled.value && NetState.now(ctx).online

    /** [key]: neuer Schlüssel, leer = den gespeicherten behalten. false = Schlüssel konnte nicht gespeichert werden */
    fun enable(key: String): Boolean {
        val k = key.trim()
        try {
            if (k.isNotEmpty()) prefs.edit().putString("key", encrypt(k)).apply()
        } catch (e: Exception) {
            Log.w(TAG, "Schlüssel speichern", e)
            return false
        }
        if (!hasKey) return false
        prefs.edit().putBoolean("on", true).apply()
        _enabled.value = true
        return true
    }

    fun disable(forgetKey: Boolean = false) {
        prefs.edit().putBoolean("on", false).apply { if (forgetKey) remove("key") }.apply()
        _enabled.value = false
    }

    @Volatile
    private var connection: HttpURLConnection? = null

    fun abort() {
        val c = connection ?: return
        Thread { runCatching { c.disconnect() } }.start()
    }

    /** Antwort laufend holen (blockierend). [messages]: Rollen system, user, assistant. [jpeg]: Foto zur letzten Frage. */
    fun stream(messages: List<Pair<String, String>>, jpeg: ByteArray?, onText: (String) -> Unit) {
        val key = decrypt(prefs.getString("key", null) ?: throw IOException(tr("Kein Schlüssel gespeichert", "No key saved")))
        val c = URL("$BASE/$MODEL:streamGenerateContent?alt=sse").openConnection() as HttpURLConnection
        connection = c
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(request(messages, jpeg).toString().toByteArray()) }
            if (c.responseCode != 200) throw IOException(errorText(c.responseCode))
            c.inputStream.bufferedReader().useLines { lines ->
                for (l in lines) if (l.startsWith("data:")) textOf(l.substring(5))?.let(onText)
            }
        } finally {
            connection = null
            c.disconnect()
        }
    }

    private fun errorText(code: Int): String = when (code) {
        400, 401, 403 -> tr("Google lehnt den Schlüssel ab. Prüfe ihn in den Einstellungen.", "Google rejected the key. Check it in the settings.")
        429 -> tr("Das Limit deines Schlüssels ist erreicht. Später nochmals versuchen oder das Modell auf dem Handy nutzen.", "Your key has reached its limit. Try again later or use the model on your phone.")
        else -> "Gemini: HTTP $code"
    }

    // ---------- Schlüssel verschlüsselt ablegen (Android Keystore) ----------

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
        }.generateKey()
    }

    private fun encrypt(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(s: String): String {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, b, 0, 12)) }
        return String(c.doFinal(b, 12, b.size - 12))
    }

    companion object {
        private const val TAG = "OnlineAi"
        private const val ALIAS = "rucksage-online-ai"
        private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"

        /** Alias von Google für das jeweils aktuelle Flash-Modell */
        const val MODEL = "gemini-flash-latest"
        const val KEY_URL = "https://aistudio.google.com/apikey"

        fun request(messages: List<Pair<String, String>>, jpeg: ByteArray?): JSONObject {
            val contents = JSONArray()
            val last = messages.indexOfLast { it.first == "user" }
            messages.forEachIndexed { i, (role, text) ->
                if (role == "system") return@forEachIndexed
                val parts = JSONArray().put(JSONObject().put("text", text))
                if (i == last && jpeg != null) parts.put(
                    JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", java.util.Base64.getEncoder().encodeToString(jpeg))),
                )
                contents.put(JSONObject().put("role", if (role == "assistant") "model" else "user").put("parts", parts))
            }
            val system = messages.filter { it.first == "system" }.joinToString("\n") { it.second }
            return JSONObject()
                .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("contents", contents)
        }

        /** Text aus einem Stück der laufenden Antwort; Gedankengänge des Modells werden weggelassen */
        fun textOf(json: String): String? = try {
            val parts = JSONObject(json).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            if (parts == null) null
            else (0 until parts.length()).map { parts.getJSONObject(it) }.filterNot { it.optBoolean("thought") }
                .joinToString("") { it.optString("text") }.ifEmpty { null }
        } catch (e: org.json.JSONException) {
            null
        }
    }
}
