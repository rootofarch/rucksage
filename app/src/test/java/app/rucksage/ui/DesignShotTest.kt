package app.rucksage.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import app.rucksage.core.AppSettings
import app.rucksage.core.Lang
import app.rucksage.nature.Ranking
import app.rucksage.nature.Species
import app.rucksage.nature.SpeciesExtras
import app.rucksage.nature.SpeciesHit
import app.rucksage.nature.SpeciesTable
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws the main screens with real data, to look at them without a phone (only with SHOT_DIR, see screenshots.yml). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h1500dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignShotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = System.getenv("SHOT_DIR")
    private val all: List<Species> by lazy { File("src/main/assets/nature/species.tsv").bufferedReader().use { SpeciesTable.readList(it) } }
    private fun sp(n: String) = all.first { it.scientific == n }
    private fun hit(n: String, p: Float) = SpeciesHit(sp(n), p, 0.7f)
    private val extras by lazy { SpeciesExtras(rule.activity, { listOf(File("../packs/photos-1.pack")) }) { all } }
    private fun photo(n: String) = extras.photo(sp(n))!!.asImageBitmap()

    private fun shot(name: String, lang: Lang.Choice = Lang.Choice.TR, dark: Boolean = false, content: @Composable () -> Unit) {
        assumeTrue(dir != null)
        Lang.init(rule.activity)
        Lang.select(lang)
        AppSettings.select(if (dark) AppSettings.Theme.DARK else AppSettings.Theme.LIGHT)
        rule.setContent {
            RucksageTheme {
                CompositionLocalProvider(LocalSpeciesExtras provides extras) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
                    }
                }
            }
        }
        // photos are decoded in the background
        repeat(10) { rule.waitForIdle(); Thread.sleep(150) }
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(dir!!).mkdirs()
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @After
    fun reset() = Lang.select(Lang.Choice.DE)

    @Composable
    private fun Result(r: Ranking, photos: Int, open: Boolean) {
        val name = { h: SpeciesHit -> h.species.displayName }
        ResultHeader(r, photos, name)
        DangerBanner(r, name)
        MorePhotos(r.top?.species, List(photos) { photo(r.top!!.species.scientific) }, open, {}, {}, {})
        r.hits.forEachIndexed { i, h -> HitCard(h, null, showEdibility = i == 0 && r.risks.isEmpty() && r.level == Ranking.Level.SURE) }
        if (r.level != Ranking.Level.UNKNOWN) Lookalikes(r.top!!.species)
    }

    private val home
        get() = HomeState(true, 2, false, "İsteğe bağlı, 0,5 GB'tan başlar", photo("Amanita muscaria"), sp("Amanita muscaria").displayName, sp("Amanita muscaria").dangerText, sp("Amanita muscaria").severity, finds = 7)

    @Test fun home() = shot("1_home_tr") { HomeContent(home, HomeActions()) }

    @Test fun homeDark() = shot("2_home_dark", dark = true) { HomeContent(home, HomeActions()) }

    @Test fun sureEdible() = shot("3_sure_tr") { Result(Ranking(listOf(hit("Lactarius deliciosus", 0.96f), hit("Lactarius deterrimus", 0.03f)), 0.8f), 1, false) }

    @Test fun deadly() = shot("4_deadly_tr") {
        val h = listOf(hit("Amanita phalloides", 0.96f), hit("Amanita citrina", 0.03f))
        Result(Ranking(h, 0.8f, risks = h), 2, true)
    }

    @Test fun unknown() = shot("5_unknown_tr") {
        val h = listOf(hit("Cortinarius violaceus", 0.31f), hit("Collybia nuda", 0.2f))
        Result(Ranking(h, 0.72f, genus = "Cortinarius", genusProbability = 0.7f, risks = listOf(h[0], hit("Cortinarius orellanus", 0.02f))), 1, false)
    }

    @Test fun animal() = shot("6_animal_en", Lang.Choice.EN, dark = true) { Result(Ranking(listOf(hit("Anas platyrhynchos", 0.97f)), 0.8f), 1, true) }

    @Test fun homeSpanish() = shot("7_home_es", Lang.Choice.ES) { HomeContent(HomeState(true, 2, false, app.rucksage.core.tr("Optional, from 0.5 GB")), HomeActions()) }

    @Test fun homeRussian() = shot("8_home_ru", Lang.Choice.RU) { HomeContent(HomeState(true, 2, false, app.rucksage.core.tr("Optional, from 0.5 GB")), HomeActions()) }

    @Test fun deadlyArabic() = shot("9_deadly_ar", Lang.Choice.AR) {
        val h = listOf(hit("Amanita phalloides", 0.96f), hit("Amanita citrina", 0.03f))
        Result(Ranking(h, 0.8f, risks = h), 2, true)
    }

    private val sizes = listOf(app.rucksage.nature.Pack.FULL to 409_700_000L, app.rucksage.nature.Pack.LITE to 40_400_000L)

    @Test fun setupOldPhone() = shot("8_setup_tr") { SetupContent(DeviceFacts(2_900_000_000, 17_000_000_000), sizes, 48_000_000, {}, { _, _ -> }) }

    @Test fun setupNewPhone() = shot("9_setup_dark_en", Lang.Choice.EN, dark = true) { SetupContent(DeviceFacts(7_600_000_000, 64_000_000_000), sizes, 48_000_000, {}, { _, _ -> }) }

    @Composable
    private fun Saving() {
        SaveFindContent(false, false, false, PlaceState.NONE, {}, {}, {})
        SaveFindContent(true, false, false, PlaceState.SEARCHING, {}, {}, {})
        SaveFindContent(true, false, false, PlaceState.KNOWN, {}, {}, {})
        FindRow(sp("Lactarius deliciosus").displayName, "2 Oca 2027 14:05", "Dere kenarında, çamların altında", photo("Lactarius deliciosus"), "") {}
        FindRow(sp("Amanita phalloides").displayName, "1 Oca 2027 11:20 · konum yok", "", photo("Amanita phalloides"), sp("Amanita phalloides").dangerText) {}
        androidx.compose.foundation.layout.Row {
            for (c in listOf(0xFF2F6B3A, 0xFFB3261E)) androidx.compose.foundation.Image(MapLayers.findIcon(c.toInt()).asImageBitmap(), null)
        }
    }

    @Test fun finds() = shot("10_finds_tr") { Saving() }

    @Test fun findsGerman() = shot("11_finds_de_dark", Lang.Choice.DE, dark = true) { Saving() }

    private fun chapter(file: String, n: Int) = app.rucksage.ai.EmergencyGuide.parse(File("src/main/assets/notfall/$file").readText())[n]

    @Test fun emergency() = shot("12_emergency_tr") { chapter("handbook_tr.txt", 11).let { EmergencyCard(it.title, it.text) } }
}
