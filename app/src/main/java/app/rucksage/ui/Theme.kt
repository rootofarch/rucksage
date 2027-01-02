package app.rucksage.ui

import app.rucksage.core.AppSettings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.rucksage.core.Lang
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection

private val Forest = Color(0xFF2F4A36)
private val ForestDark = Color(0xFFA9CBAE)
private val Clay = Color(0xFF9C4F2E)
private val Sand = Color(0xFFF5F1E4)

private val LightColors = lightColorScheme(
    primary = Forest,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3D2),
    onPrimaryContainer = Color(0xFF12271A),
    secondary = Clay,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6DCCB),
    onSecondaryContainer = Color(0xFF3A1606),
    background = Sand,
    onBackground = Color(0xFF1C1B18),
    surface = Sand,
    onSurface = Color(0xFF1C1B18),
    surfaceVariant = Color(0xFFE5E0CF),
    onSurfaceVariant = Color(0xFF4A473F),
    surfaceContainer = Color(0xFFEDE8D7),
    surfaceContainerLow = Color(0xFFF1EDDE),
    surfaceContainerHigh = Color(0xFFE8E2CE),
    surfaceContainerHighest = Color(0xFFE0DAC5),
    outline = Color(0xFF7B776C),
    outlineVariant = Color(0xFFD5CFB9),
    error = Color(0xFF9B2C12),
    onError = Color.White,
    errorContainer = Color(0xFFF8DACE),
    onErrorContainer = Color(0xFF6A1E0C),
)

private val DarkColors = darkColorScheme(
    primary = ForestDark,
    onPrimary = Color(0xFF14301D),
    primaryContainer = Color(0xFF2F4A36),
    onPrimaryContainer = Color(0xFFD3E3D2),
    secondary = Color(0xFFF0B597),
    onSecondary = Color(0xFF4C1F0A),
    secondaryContainer = Color(0xFF6B3319),
    onSecondaryContainer = Color(0xFFF6DCCB),
    background = Color(0xFF151513),
    onBackground = Color(0xFFECE8DA),
    surface = Color(0xFF151513),
    onSurface = Color(0xFFECE8DA),
    surfaceContainer = Color(0xFF1F1F1B),
    surfaceContainerLow = Color(0xFF1B1B18),
    surfaceContainerHigh = Color(0xFF292923),
    surfaceContainerHighest = Color(0xFF34342D),
    surfaceVariant = Color(0xFF34342D),
    onSurfaceVariant = Color(0xFFC9C6B8),
    outline = Color(0xFF939082),
    outlineVariant = Color(0xFF45443B),
    error = Color(0xFFFFB59D),
    errorContainer = Color(0xFF5C1D0C),
    onErrorContainer = Color(0xFFFFDBCF),
)

/** Green of the large card on the home screen and red for deadly species: the same in light and dark */
val HeroGreen = Forest
val HeroButton = Color(0xFFEAE3C8)
val HeroOnButton = Color(0xFF1F3326)
val DeadlyRed = Color(0xFF7D1D0A)

@Composable
fun RucksageTheme(content: @Composable () -> Unit) {
    val dark = AppSettings.isDark()
    AppDensity {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = typographyFor(app.rucksage.core.Lang.current),
            content = content,
        )
    }
}

/**
 * Font size from the settings on top of the phone's setting, plus the writing direction of the app language. Android gives dialogs
 * the normal density again, so they call this themselves once more (computed absolutely, not twice).
 */
@Composable
fun AppDensity(content: @Composable () -> Unit) {
    // full-screen dialogs have their own window: dark status bar icons on a light background
    val view = androidx.compose.ui.platform.LocalView.current
    val dark = AppSettings.isDark()
    androidx.compose.runtime.SideEffect {
        (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    val density = Density(ctx.resources.displayMetrics.density, cfg.fontScale * AppSettings.fontScale)
    // Writing direction by app language (Arabic right to left), independent of the phone's language
    val direction = if (Lang.current.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalDensity provides density, LocalLayoutDirection provides direction, content = content)
}
