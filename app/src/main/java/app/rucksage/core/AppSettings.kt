package app.rucksage.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Settings of the app (theme, font size etc.). Compose state, so changes are visible at once.
 * The language is in [Lang].
 */
object AppSettings {
    enum class Theme { SYSTEM, LIGHT, DARK }

    private var prefs: SharedPreferences? = null

    var theme by mutableStateOf(Theme.SYSTEM)
        private set

    /** Extra factor on top of the phone's font size */
    var fontScale by mutableFloatStateOf(1f)
        private set

    /** Darken Wikipedia articles in the dark theme */
    var darkArticles by mutableStateOf(true)
        private set

    /** Keep the screen on while the app is open (e.g. while reading instructions) */
    var keepScreenOn by mutableStateOf(false)
        private set

    /** Map from the internet instead of the downloaded one – only after consent */
    var onlineMap by mutableStateOf(false)
        private set

    /** Show saved finds on the map */
    var findsOnMap by mutableStateOf(true)
        private set

    val FONT_STEPS = listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f)

    fun init(ctx: Context) {
        val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        prefs = p
        theme = runCatching { Theme.valueOf(p.getString("theme", Theme.SYSTEM.name)!!) }.getOrDefault(Theme.SYSTEM)
        fontScale = p.getFloat("fontScale", 1f).coerceIn(FONT_STEPS.first(), FONT_STEPS.last())
        darkArticles = p.getBoolean("darkArticles", true)
        keepScreenOn = p.getBoolean("keepScreenOn", false)
        onlineMap = p.getBoolean("onlineMap", false)
        findsOnMap = p.getBoolean("findsOnMap", true)
    }

    fun select(t: Theme) {
        theme = t
        prefs?.edit()?.putString("theme", t.name)?.apply()
    }

    fun selectFontScale(f: Float) {
        fontScale = f.coerceIn(FONT_STEPS.first(), FONT_STEPS.last())
        prefs?.edit()?.putFloat("fontScale", fontScale)?.apply()
    }

    fun selectDarkArticles(on: Boolean) {
        darkArticles = on
        prefs?.edit()?.putBoolean("darkArticles", on)?.apply()
    }

    fun selectKeepScreenOn(on: Boolean) {
        keepScreenOn = on
        prefs?.edit()?.putBoolean("keepScreenOn", on)?.apply()
    }

    fun selectFindsOnMap(on: Boolean) {
        findsOnMap = on
        prefs?.edit()?.putBoolean("findsOnMap", on)?.apply()
    }

    fun selectOnlineMap(on: Boolean) {
        onlineMap = on
        prefs?.edit()?.putBoolean("onlineMap", on)?.apply()
    }

    @Composable
    fun isDark(): Boolean = when (theme) {
        Theme.SYSTEM -> isSystemInDarkTheme()
        Theme.LIGHT -> false
        Theme.DARK -> true
    }
}
