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
import app.rucksage.core.Language

@OptIn(ExperimentalTextApi::class)
private fun font(res: Int, w: Int, style: FontStyle = FontStyle.Normal) =
    Font(res, FontWeight(w), style, variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Text, nur lateinische Schrift */
val Figtree = FontFamily(
    font(R.font.figtree, 400), font(R.font.figtree, 500), font(R.font.figtree, 600), font(R.font.figtree, 700),
    font(R.font.figtree_italic, 400, FontStyle.Italic), font(R.font.figtree_italic, 600, FontStyle.Italic),
)

/** Grosse Überschriften */
val Bricolage = FontFamily(font(R.font.bricolage_grotesque, 600), font(R.font.bricolage_grotesque, 700))

private val LatinTypography by lazy { typography(Bricolage, Figtree) }

/** Arabisch, Bengalisch, Chinesisch, Hindi, Russisch: ganz in der Systemschrift, sonst mischen sich zwei Schriften in einem Wort */
private val SystemTypography by lazy { typography(FontFamily.Default, FontFamily.Default) }

fun typographyFor(l: Language): Typography = when (l) {
    Language.AR, Language.BN, Language.ZH, Language.HI, Language.RU -> SystemTypography
    else -> LatinTypography
}

private fun typography(heads: FontFamily, texts: FontFamily) = Typography().run {
    fun TextStyle.head() = copy(fontFamily = heads, fontWeight = FontWeight.Bold, letterSpacing = if (heads == Bricolage) (-0.02).em else 0.em)
    fun TextStyle.text() = copy(fontFamily = texts)
    Typography(
        displayLarge.head(), displayMedium.head(), displaySmall.head(),
        headlineLarge.head(), headlineMedium.head(), headlineSmall.head(),
        titleLarge.head(), titleMedium.text(), titleSmall.text(),
        bodyLarge.text(), bodyMedium.text(), bodySmall.text(),
        labelLarge.text(), labelMedium.text(), labelSmall.text(),
    )
}
