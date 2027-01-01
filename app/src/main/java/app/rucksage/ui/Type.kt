package app.rucksage.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import app.rucksage.R

@OptIn(ExperimentalTextApi::class)
private fun font(res: Int, w: Int, style: FontStyle = FontStyle.Normal) =
    Font(res, FontWeight(w), style, variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Text. Schriften ohne Zeichen für z.B. Arabisch oder Chinesisch ersetzt Android selbst. */
val Figtree = FontFamily(
    font(R.font.figtree, 400), font(R.font.figtree, 500), font(R.font.figtree, 600), font(R.font.figtree, 700),
    font(R.font.figtree_italic, 400, FontStyle.Italic), font(R.font.figtree_italic, 600, FontStyle.Italic),
)

/** Grosse Überschriften */
val Bricolage = FontFamily(font(R.font.bricolage_grotesque, 600), font(R.font.bricolage_grotesque, 700))

val RucksageTypography = Typography().run {
    fun TextStyle.head() = copy(fontFamily = Bricolage, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    fun TextStyle.text() = copy(fontFamily = Figtree)
    Typography(
        displayLarge.head(), displayMedium.head(), displaySmall.head(),
        headlineLarge.head(), headlineMedium.head(), headlineSmall.head(),
        titleLarge.head(), titleMedium.text(), titleSmall.text(),
        bodyLarge.text(), bodyMedium.text(), bodySmall.text(),
        labelLarge.text(), labelMedium.text(), labelSmall.text(),
    )
}
