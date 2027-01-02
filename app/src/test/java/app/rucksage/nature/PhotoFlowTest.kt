package app.rucksage.nature

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.rucksage.ai.ImagePrep
import app.rucksage.core.Downloads
import app.rucksage.core.Storage
import app.rucksage.wiki.WikiLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

/**
 * Der Weg eines Fotos wie auf dem Handy, mit echtem Android-Code (Robolectric):
 * Foto öffnen → drehen/verkleinern → Bitmap → Erkennung.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoFlowTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun fixture(): File {
        val f = File(ctx.cacheDir, "baerlauch_exif6.jpg")
        javaClass.getResourceAsStream("/nature/baerlauch_exif6.jpg")!!.use { input -> f.outputStream().use { input.copyTo(it) } }
        return f
    }

    @Test
    fun preparesPhotoWithExifRotation() {
        val out = ImagePrep.prepare(ctx, Uri.fromFile(fixture()), File(ctx.filesDir, "t").apply { mkdirs() })
        assertNotNull("Foto wurde nicht geöffnet", out)
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(out!!.absolutePath, b)
        // gespeichert hochkant 720×960 mit EXIF «90° drehen» → quer, auf 896 px verkleinert
        assertEquals(896, b.outWidth)
        assertEquals(672, b.outHeight)
    }

    @Test
    fun unreadablePhotoGivesNull() {
        val bad = File(ctx.cacheDir, "kaputt.jpg").apply { writeText("kein Bild") }
        assertEquals(null, ImagePrep.prepare(ctx, Uri.fromFile(bad), ctx.filesDir))
    }

    @Test
    fun natureEngineIdentifiesGalleryPhoto() {
        val model = System.getenv("NATURE_MODEL")
        assumeTrue("NATURE_MODEL nicht gesetzt", model != null && File(model).exists())
        val list = PackList.load(ctx)
        val e = ctx.getSharedPreferences("nature", Context.MODE_PRIVATE).edit().putString("pack", Pack.FULL.name)
        for ((f, src) in list.files(Pack.FULL).zip(listOf(File(model!!), File("../packs/" + list.table(Pack.FULL).name)))) {
            val target = File(Storage.modelDir(ctx), f.name)
            target.delete()
            Files.createSymbolicLink(target.toPath(), src.absoluteFile.toPath())
            e.putBoolean("ok:" + f.name, true)
        }
        e.commit()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val downloads = Downloads(ctx, scope)
        val engine = NatureEngine(ctx, scope, downloads, WikiLibrary(ctx, scope))
        assertTrue(engine.installed.value)

        engine.identifyPhoto(Uri.fromFile(fixture()))
        val deadline = System.currentTimeMillis() + 120_000
        while (System.currentTimeMillis() < deadline) {
            val c = engine.current.value
            if (engine.error.value != null || (c != null && !c.busy && c.articles.isNotEmpty() || c?.ranking != null && c.error == null && !c.busy)) break
            Thread.sleep(100)
        }
        assertEquals(null, engine.error.value)
        val r = engine.current.value?.ranking
        assertNotNull("keine Bestimmung", r)
        println("Galerie-Foto -> ${r!!.top?.species?.scientific} ${r.top?.probability} (${r.verdict})")
        assertEquals("Allium ursinum", r.top?.species?.scientific)
        assertEquals("Bärlauch", r.top?.species?.german)
    }

    private fun engine(): NatureEngine {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        return NatureEngine(ctx, scope, Downloads(ctx, scope), WikiLibrary(ctx, scope))
    }

    private fun waitFor(ms: Long = 120_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!done() && System.currentTimeMillis() < end) Thread.sleep(50)
        assertTrue("dauert zu lange", done())
    }

    /** Update von 0.3: das grosse Modell bleibt, nur die Tabellen fehlen */
    @Test
    fun updateFrom03KeepsTheModel() {
        val model = File(Storage.modelDir(ctx), "bioclip2-vision-int8.onnx").apply { writeText("x") }
        ctx.getSharedPreferences("nature", Context.MODE_PRIVATE).edit().putBoolean("verified", true).commit()
        val e = engine()
        assertEquals(Pack.FULL, e.wanted.value)
        assertEquals(false, e.installed.value)
        assertEquals(listOf(e.packs.table(Pack.FULL).name, e.packs.plants(Pack.FULL)!!.name), e.missing(Pack.FULL).map { it.name })
        assertTrue(model.exists())
    }

    /** Lite fertig heruntergeladen: prüfen, umschalten, altes Modell löschen, Foto bestimmen */
    @Test
    fun liteReplacesFullAndIdentifies() {
        val list = PackList.load(ctx)
        val src = list.files(Pack.LITE).map { File("../packs/" + it.name) }
        assumeTrue("tools/packs.py fetch fehlt", src.all { it.exists() })
        val old = list.files(Pack.FULL).map { File(Storage.modelDir(ctx), it.name).apply { writeText("x") } }
        val p = ctx.getSharedPreferences("nature", Context.MODE_PRIVATE).edit().putString("pack", Pack.LITE.name)
        list.files(Pack.FULL).forEach { p.putBoolean("ok:" + it.name, true) }
        p.commit()
        src.forEach { it.copyTo(File(Storage.modelDir(ctx), it.name), overwrite = true) }
        val e = engine()
        waitFor { e.pack.value == Pack.LITE && old.none { it.exists() } }
        e.identifyPhoto(Uri.fromFile(fixture()))
        waitFor { e.error.value != null || e.current.value?.let { it.ranking != null || it.error != null } == true }
        assertEquals(null, e.error.value ?: e.current.value?.error)
        // Lite ist weniger genau: bei diesem Foto steht Bärlauch an zweiter Stelle, hinter dem giftigen Milchstern
        val r = e.current.value!!.ranking!!
        assertTrue(r.hits.take(3).any { it.species.scientific == "Allium ursinum" })
        assertTrue(r.risks.isNotEmpty())
        assertTrue(r.plantsOnly)
    }
}
